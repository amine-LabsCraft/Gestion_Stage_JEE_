<#
.SYNOPSIS
  Lance StageENSA en local : MySQL et Mailpit (Docker Compose), backend Spring Boot, frontend React (Vite).

.DESCRIPTION
  En démonstration, affiche dans le terminal le mot de passe commun issu du processus ou, à défaut,
  de la seule clé STAGEENSA_DEMO_PASSWORD de .env. Utiliser -HideAccounts pour une projection.
  Spring et Compose chargent leur propre configuration. Aucun mot de passe dans .run ou les arguments.
  Les journaux et l'annuaire local sont ignorés par Git.

.EXAMPLE
  .\docs\start-stageensa.ps1                  # première installation si le schéma est vierge
  .\docs\start-stageensa.ps1 -Seed            # démonstration, base recréée avec le jeu fictif
  .\docs\start-stageensa.ps1 -Mode dev        # base de travail stageensa, sans jeu de démonstration
  .\docs\start-stageensa.ps1 -Build           # recompile le jar avant le lancement
  .\docs\start-stageensa.ps1 -Status          # état des services
  .\docs\start-stageensa.ps1 -Stop            # arrête frontend, backend et conteneurs (données conservées)
  .\docs\start-stageensa.ps1 -Accounts       # réafficher les comptes de la démo active
  .\docs\start-stageensa.ps1 -HideAccounts   # lancer sans montrer les comptes
#>
[CmdletBinding()]
param(
  [ValidateSet('demo', 'dev', 'prod')] [string] $Mode = 'demo',
  [switch] $Seed,
  [switch] $NoSeed,
  [switch] $Build,
  [switch] $NoDocker,
  [switch] $NoBrowser,
  [switch] $Stop,
  [switch] $KeepDocker,
  [switch] $Status,
  [switch] $Accounts,
  [switch] $HideAccounts,
  [ValidateRange(1,65535)] [int] $ApiPort = 8080,
  [ValidateRange(1,65535)] [int] $WebPort = 5173,
  [string] $DemoDatabase = 'stageensa_demo',
  [int] $TimeoutSeconds = 240
)

# Les commandes natives (docker, java, npm) écrivent sur stderr : ne pas en faire des erreurs bloquantes (PowerShell 5.1).
$ErrorActionPreference = 'Continue'
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$Backend = Join-Path $Root 'backend'
$Frontend = Join-Path $Root 'frontend'
$RunDir = Join-Path $Root '.run'
$PidFile = Join-Path $RunDir 'pids.json'
$Jar = Join-Path $Backend 'target\stageensa-1.0.0.jar'
$AccountsFile = Join-Path $RunDir 'comptes-demo.json'
$Vite = Join-Path $Frontend 'node_modules\vite\bin\vite.js'

function Write-Step([string] $Text) { Write-Host "`n==> $Text" -ForegroundColor Cyan }
function Write-Ok([string] $Text) { Write-Host "    OK  $Text" -ForegroundColor Green }
function Write-Warn([string] $Text) { Write-Host "    !   $Text" -ForegroundColor Yellow }
$script:Started = @()
function Stop-WithError([string] $Text) {
  Write-Host "`nERREUR : $Text" -ForegroundColor Red
  # Un échec ne laisse aucun processus lancé par ce script.
  foreach ($proc in $script:Started) {
    if (-not $proc.HasExited) { Stop-Tree $proc.Id }
  }
  if ($script:Started.Count -gt 0 -and (Test-Path $PidFile)) { Remove-Item $PidFile -Force }
  exit 1
}

function Test-PortListening([int] $Port) {
  return [bool](Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
}

function Test-Command([string] $Name) { return [bool](Get-Command $Name -ErrorAction SilentlyContinue) }

function Invoke-Native([string] $File, [string[]] $Arguments, [string] $WorkDir = $Root) {
  Push-Location $WorkDir
  try { & $File @Arguments | Out-Host; return $LASTEXITCODE } finally { Pop-Location }
}

function Stop-Tree([int] $ProcessId) {
  if (Get-Process -Id $ProcessId -ErrorAction SilentlyContinue) {
    & taskkill.exe /PID $ProcessId /T /F *> $null
  }
}

function Read-Pids {
  if (Test-Path -LiteralPath $PidFile) {
    try { return Get-Content -LiteralPath $PidFile -Raw -Encoding UTF8 | ConvertFrom-Json -ErrorAction Stop }
    catch { Write-Warn 'Fichier PID illisible, aucun processus associé.' }
  }
  return $null
}

function Show-Status {
  Write-Step 'État des services StageENSA'
  $pids = Read-Pids
  foreach ($name in 'backend', 'frontend') {
    $id = $null
    if ($pids) { $id = $pids.$name }
    if (Test-StageProcess $pids $name) { Write-Ok "$name (PID $id)" }
    else { Write-Warn "$name arrêté" }
  }
  if ($pids) {
    if (Test-StagePortOwner $pids backend $pids.apiPort) { Write-Ok "API sur le port $($pids.apiPort)" }
    if (Test-StagePortOwner $pids frontend $pids.webPort) { Write-Ok "interface sur le port $($pids.webPort)" }
  }
  if (Test-Command 'docker') { Invoke-Native 'docker' @('compose', 'ps') | Out-Null }
}

# Un package interrompu (JAR verrouillé par une API active) laisse un JAR récent mais sans classe principale.
function Test-StageJarRunnable {
  $archive = $null
  $reader = $null
  try {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [IO.Compression.ZipFile]::OpenRead($Jar)
    $entry = $archive.GetEntry('META-INF/MANIFEST.MF')
    if (-not $entry) { return $false }
    $reader = New-Object IO.StreamReader($entry.Open())
    return $reader.ReadToEnd() -match '(?m)^Main-Class:'
  } catch { return $false }
  finally {
    if ($reader) { $reader.Dispose() }
    if ($archive) { $archive.Dispose() }
  }
}

function Test-StageJarBuild {
  if ($Build -or -not (Test-Path -LiteralPath $Jar -PathType Leaf)) { return $true }
  if (-not (Test-StageJarRunnable)) { return $true }
  $stamp = (Get-Item -LiteralPath $Jar).LastWriteTimeUtc
  if ((Get-Item -LiteralPath (Join-Path $Backend 'pom.xml')).LastWriteTimeUtc -gt $stamp) { return $true }
  return [bool](Get-ChildItem -LiteralPath (Join-Path $Backend 'src\main') -Recurse -File |
    Where-Object { $_.LastWriteTimeUtc -gt $stamp } | Select-Object -First 1)
}

function Test-StageNodeInstall {
  $installed = Join-Path $Frontend 'node_modules\.package-lock.json'
  if (-not (Test-Path -LiteralPath $installed) -or -not (Test-Path -LiteralPath $Vite)) { return $true }
  $lock = Get-Item -LiteralPath (Join-Path $Frontend 'package-lock.json')
  return $lock.LastWriteTimeUtc -gt (Get-Item -LiteralPath $installed -Force).LastWriteTimeUtc
}

function Get-StageDemoPassword {
  if ($Mode -ne 'demo' -or $HideAccounts) { return }
  if (-not [string]::IsNullOrWhiteSpace($env:STAGEENSA_DEMO_PASSWORD)) { return $env:STAGEENSA_DEMO_PASSWORD }
  $source = Join-Path $Root '.env'
  if (-not (Test-Path -LiteralPath $source)) { return }
  # Ne conserver que cette clé. Le générateur produit une valeur Base64URL sans guillemets.
  $reader = [IO.File]::OpenText($source)
  try {
    while ($null -ne ($line = $reader.ReadLine())) {
      if ($line -cmatch '^\s*STAGEENSA_DEMO_PASSWORD\s*=\s*(.*)$') {
        $value = $Matches[1].Trim()
        if ($value -match '^([''"])(.*)\1$') { return $Matches[2] }
        return $value
      }
    }
  } finally { $reader.Dispose() }
}

function Get-StageMailFallback {
  # Clé indépendante pour une démo antérieure à C1. Priorité à la configuration de Spring.
  Add-Type -AssemblyName System.Security
  $path = Join-Path $RunDir 'courrier-demo.dpapi'
  $scope = [Security.Cryptography.DataProtectionScope]::CurrentUser
  if (-not (Test-Path -LiteralPath $path)) {
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $key = New-Object byte[] 32
    try {
      $rng.GetBytes($key)
      $protected = [Security.Cryptography.ProtectedData]::Protect($key, $null, $scope)
      $stream = [IO.File]::Open($path, 'CreateNew', 'Write', 'None')
      try { $stream.Write($protected, 0, $protected.Length) } finally { $stream.Dispose() }
    } finally { $rng.Dispose(); [Array]::Clear($key, 0, $key.Length) }
  }
  $bytes = [Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($path), $null, $scope)
  try { return [Convert]::ToBase64String($bytes) } finally { [Array]::Clear($bytes, 0, $bytes.Length) }
}

function Test-StageProcess($State, [string] $Name) {
  if (-not $State -or -not $State.$Name) { return $false }
  $stamp = $Name + 'Started'
  $proc = Get-Process -Id ([int]$State.$Name) -ErrorAction SilentlyContinue
  if (-not $proc -or -not $State.$stamp -or "$($proc.StartTime.ToUniversalTime().Ticks)" -ne $State.$stamp) {
    return $false
  }
  $cmd = (Get-CimInstance Win32_Process -Filter "ProcessId=$($proc.Id)" -ErrorAction SilentlyContinue).CommandLine
  if (-not $cmd) { return $false }
  if ($Name -eq 'backend') { return $proc.ProcessName -eq 'java' -and $cmd.Contains($Jar) }
  return $proc.ProcessName -eq 'node' -and $cmd.Contains($Vite)
}

function Test-StagePortOwner($State, [string] $Name, [int] $Port) {
  if (-not (Test-StageProcess $State $Name)) { return $false }
  $listening = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
  return [bool]($listening | Where-Object { $_.LocalAddress -eq '127.0.0.1' -and $_.OwningProcess -eq $State.$Name })
}

function Test-StageResponse([string] $Uri, [string] $Pattern) {
  try {
    $page = Invoke-WebRequest -UseBasicParsing -Uri $Uri -TimeoutSec 3 -MaximumRedirection 0 -ErrorAction Stop
    # Windows PowerShell 5.1 rend le type JSON d'Actuator sous forme d'octets.
    $text = if ($page.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($page.Content) } else { $page.Content }
    return $page.StatusCode -eq 200 -and $text -match $Pattern
  } catch { return $false }
}

function Test-StageRunning($State) {
  return (Test-StagePortOwner $State 'backend' $State.apiPort) -and
    (Test-StagePortOwner $State 'frontend' $State.webPort) -and
    (Test-StageResponse "http://127.0.0.1:$($State.apiPort)/actuator/health" '"status"\s*:\s*"UP"') -and
    (Test-StageResponse "http://127.0.0.1:$($State.webPort)/" 'StageENSA')
}

function Test-StageLogin($State, $Entry, [string] $Secret) {
  # Un conteneur de cookies neuf par profil, sans redirection ni proxy, même pour un 3xx.
  $origin = [Uri]"http://127.0.0.1:$($State.apiPort)/api/v1/session/"
  $handler = [Net.Http.HttpClientHandler]::new()
  $handler.UseProxy = $false
  $handler.AllowAutoRedirect = $false
  $client = [Net.Http.HttpClient]::new($handler)
  $client.Timeout = [TimeSpan]::FromSeconds(10)
  $client.BaseAddress = $origin
  try {
    $csrf = $client.GetAsync('csrf').GetAwaiter().GetResult()
    if (-not $csrf.IsSuccessStatusCode) { return $false }
    $csrf.Dispose()
    $authenticated = $false
    foreach ($operation in 'login', 'logout') {
      $cookie = $handler.CookieContainer.GetCookies($origin)['XSRF-TOKEN']
      if (-not $cookie) { return $false }
      $client.DefaultRequestHeaders.Clear()
      $client.DefaultRequestHeaders.Add('X-XSRF-TOKEN', $cookie.Value)
      $json = '{}'
      if ($operation -eq 'login') {
        $json = @{email=$Entry.adresse; password=$Secret} | ConvertTo-Json -Compress
      }
      $body = [Net.Http.StringContent]::new($json, [Text.Encoding]::UTF8, 'application/json')
      try {
        $reply = $client.PostAsync($operation, $body).GetAwaiter().GetResult()
        try {
          if (-not $reply.IsSuccessStatusCode) { return $false }
          $result = $reply.Content.ReadAsStringAsync().GetAwaiter().GetResult() | ConvertFrom-Json -ErrorAction Stop
        } finally { $reply.Dispose() }
      } finally { $body.Dispose() }
      if ($operation -eq 'login') {
        $authenticated = $result.authenticated -eq $true -and $result.email -eq $Entry.adresse
        if ($Entry.type -in 'RESPONSABLE','TUTEUR') {
          $authenticated = $authenticated -and $result.role -eq 'ENTREPRISE' -and
            $result.company.manager -eq ($Entry.type -eq 'RESPONSABLE')
        } else { $authenticated = $authenticated -and $result.role -eq $Entry.type }
      } else { return $authenticated -and $result.loggedOut -eq $true }
    }
  } catch { return $false } finally { $client.Dispose() }
}

function Write-StageAccount($Entry, [string] $Secret, [string] $Note) {
  $access = switch ($Entry.etat) {
    'DESACTIVE' { 'compte désactivé' }
    'INVITATION' { 'invitation en attente' }
    'PERSONNALISE' { 'mot de passe personnalisé' }
    'ACTIF' {
      if ($Secret) { "mot de passe $Secret" } else { 'mot de passe commun non vérifié' }
    }
    default { 'état inconnu' }
  }
  $name = $Entry.nom -replace '[\p{Cc}\p{Cf}]',' '
  $context = $Entry.contexte -replace '[\p{Cc}\p{Cf}]',' '
  Write-Host "    $name | $($Entry.adresse) | $access | $context$Note"
}

function Show-StageAccounts($State) {
  if ($Mode -ne 'demo' -or $State.mode -ne 'demo' -or $HideAccounts) { return }
  if (-not (Test-Path -LiteralPath $AccountsFile)) { Write-Warn 'Annuaire de démonstration absent.'; return }
  $groups = [ordered]@{COORDINATEUR='Coordination'; ENSEIGNANT='Enseignants'
    RESPONSABLE="Responsables d’entreprise"; TUTEUR='Tuteurs'; ETUDIANT='Étudiants'}
  try {
    $rows = @(Get-Content -LiteralPath $AccountsFile -Raw -Encoding UTF8 -ErrorAction Stop |
      ConvertFrom-Json -ErrorAction Stop | ForEach-Object { $_ })
    foreach ($entry in $rows) {
      if (-not $groups.Contains($entry.type) -or $entry.adresse -notmatch '^[^@\s\p{Cc}\p{Cf}]+@(?:[a-z0-9-]+\.)*stageensa\.example\z') {
        throw 'Annuaire invalide'
      }
    }
  } catch { Write-Warn 'Annuaire de démonstration illisible ou incohérent.'; return }
  if (-not $rows.Count) { Write-Warn 'Aucun compte fictif. Pour initialiser, -Seed efface les essais de la base de démo.'; return }
  if (-not (Test-StagePortOwner $State 'backend' $State.apiPort)) {
    Write-Warn 'Identité du serveur non confirmée. Aucun compte affiché.'; return
  }
  Add-Type -AssemblyName System.Net.Http
  $secret = Get-StageDemoPassword
  $picks = @{}
  $ok = @{}
  foreach ($type in $groups.Keys) {
    $pick = $rows | Where-Object { $_.type -eq $type -and $_.etat -eq 'ACTIF' } | Select-Object -First 1
    $picks[$type] = $pick
    $ok[$type] = $pick -and $secret -and (Test-StageLogin $State $pick $secret)
  }
  Write-Step "Pour commencer · $($rows.Count) comptes fictifs"
  foreach ($type in $groups.Keys) {
    Write-Host "  $($groups[$type])"
    if ($ok[$type]) { Write-StageAccount $picks[$type] $secret ' | connexion vérifiée' }
    elseif ($picks[$type]) { Write-StageAccount $picks[$type] '' ' | échec de connexion ou de déconnexion' }
    else { Write-Warn 'Aucun compte disponible avec le mot de passe commun.' }
  }
  if ($ok.Values -contains $false) {
    Write-Warn 'Le mot de passe commun peut être absent, différent à la création de la base ou modifié pour ce compte.'
    Write-Warn 'Si nécessaire, arrêter avec -Stop puis relancer avec -Seed. Attention, -Seed efface les essais de la démo.'
  }
  foreach ($type in $groups.Keys) {
    $members = @($rows | Where-Object { $_.type -eq $type })
    Write-Step "$($groups[$type]) ($($members.Count))"
    $shared = if ($ok[$type]) { $secret } else { '' }
    foreach ($member in $members) { Write-StageAccount $member $shared '' }
  }
}

function Show-StageReady($State) {
  Write-Host ''
  Write-Host "StageENSA est lancé en mode $($State.mode)." -ForegroundColor Green
  Write-Host "  Application      http://127.0.0.1:$($State.webPort)"
  Write-Host "  API (Swagger)    http://127.0.0.1:$($State.apiPort)/api/v1/docs"
  Write-Host "  OpenAPI (JSON)   http://127.0.0.1:$($State.apiPort)/api/v1/openapi"
  if ($State.mailpitPort) { Write-Host "  Mailpit          http://127.0.0.1:$($State.mailpitPort)" }
  Write-Host "  Journaux         $RunDir"
  Write-Host '  Arrêt            .\docs\start-stageensa.ps1 -Stop'
  Show-StageAccounts $State
  if (-not $NoBrowser) { Start-Process "http://127.0.0.1:$($State.webPort)" | Out-Null }
}

# L'import par les tests ne lance rien.
if ($MyInvocation.InvocationName -eq '.') { return }
if ($Status) { Show-Status; exit 0 }
if ($Seed -and $NoSeed) { Stop-WithError '-Seed et -NoSeed sont incompatibles.' }
if ($Seed -and $Mode -ne 'demo') { Stop-WithError '-Seed est exclusivement réservé à la démonstration.' }
if ($Accounts -and ($HideAccounts -or $Stop -or $Build -or $Seed)) {
  Stop-WithError 'Utiliser -Accounts seul pour consulter la démonstration en cours.'
}
if ($Mode -eq 'demo' -and $DemoDatabase -cnotmatch '^[A-Za-z0-9_]+_demo$') {
  Stop-WithError 'Le nom de la base de démonstration doit se terminer par _demo.'
}
$existing = Read-Pids
if ($Stop) {
  Write-Step 'Arrêt de StageENSA'
  if (-not $existing) { Write-Warn 'Aucune instance enregistrée.'; exit 0 }
  foreach ($name in 'frontend', 'backend') {
    if (Test-StageProcess $existing $name) {
      Stop-Tree ([int] $existing.$name)
      Write-Ok "$name arrêté (PID $($existing.$name))"
    } else { Write-Warn "$name absent ou PID non reconnu, aucun arrêt forcé." }
  }
  if (-not $KeepDocker -and $existing.docker -and (Test-Command 'docker')) {
    $code = Invoke-Native 'docker' @('compose', 'stop')
    if ($code -ne 0) { Stop-WithError 'Arrêt de Docker Compose incomplet.' }
    Write-Ok 'conteneurs MySQL et Mailpit arrêtés (volumes conservés)'
  }
  Remove-Item -LiteralPath $PidFile -Force
  exit 0
}
if ($Accounts -and ($Mode -ne 'demo' -or ($existing -and $existing.mode -ne 'demo'))) {
  Write-Warn 'Affichage réservé à la démonstration.'; exit 0
}
if ($Mode -eq 'prod') { Stop-WithError 'Ce lanceur local accepte les modes demo et dev.' }
if ($existing -and (Test-StageRunning $existing)) {
  if ($existing.mode -ne $Mode -or
      ($PSBoundParameters.ContainsKey('ApiPort') -and $existing.apiPort -ne $ApiPort) -or
      ($PSBoundParameters.ContainsKey('WebPort') -and $existing.webPort -ne $WebPort) -or
      ($Mode -eq 'demo' -and $PSBoundParameters.ContainsKey('DemoDatabase') -and $existing.database -ne $DemoDatabase)) {
    Stop-WithError 'Une autre configuration StageENSA est active. Utiliser -Stop avant de changer de configuration.'
  }
  if ($Accounts) { Show-StageAccounts $existing; exit 0 }
  Write-Ok 'StageENSA répond déjà. Instance conservée.'
  if ($Seed -or $Build) { Write-Warn 'Pour appliquer -Seed ou -Build, arrêter au préalable avec -Stop.' }
  if (-not $Build -and (Test-StageJarBuild)) {
    Write-Warn 'Le code du serveur a changé depuis son lancement. Arrêter avec -Stop, puis relancer pour appliquer la nouvelle version.'
  }
  Show-StageReady $existing
  exit 0
}
if ($Accounts) { Stop-WithError 'Aucune démonstration prête. Lancer StageENSA avant -Accounts.' }
if ($existing -and ((Test-StageProcess $existing 'backend') -or (Test-StageProcess $existing 'frontend'))) {
  Stop-WithError 'Instance incomplète. Vérifier -Status et utiliser -Stop avant de relancer.'
}
if ($ApiPort -eq $WebPort) { Stop-WithError 'Choisir des ports distincts pour les deux services.' }
# L'adresse de l'API n'est pas saisie par l'utilisateur : sans choix explicite, prendre le port libre suivant.
if (-not $PSBoundParameters.ContainsKey('ApiPort') -and (Test-PortListening $ApiPort)) {
  $free = ($ApiPort + 1)..($ApiPort + 20) | Where-Object { $_ -ne $WebPort -and -not (Test-PortListening $_) } |
    Select-Object -First 1
  if ($free) {
    Write-Warn "Port $ApiPort occupé par un autre programme, laissé intact. L'API utilise le port $free."
    $ApiPort = $free
  }
}
foreach ($port in $ApiPort, $WebPort) {
  if (Test-PortListening $port) {
    Stop-WithError "Le port $port appartient à un autre programme. Aucun arrêt effectué. Choisir -ApiPort / -WebPort."
  }
}

# ---------------------------------------------------------------- prérequis
Write-Step 'Vérification des prérequis'
if (-not (Test-Command 'java')) { Stop-WithError 'Java 21 introuvable. Installer un JDK 21.0.13 ou plus récent et renseigner JAVA_HOME.' }
$javaVersion = (& java -XshowSettings:properties -version 2>&1 | Select-String 'java.version =' | Select-Object -First 1).ToString()
$javaMajor = [int](($javaVersion -split '=')[1].Trim().Split('.')[0])
if ($javaMajor -lt 21) { Stop-WithError "Java $javaMajor détecté, Java 21 requis." }
Write-Ok "Java $(($javaVersion -split '=')[1].Trim())"
if (-not (Test-Command 'node')) { Stop-WithError 'Node.js 22.12 ou plus récent introuvable.' }
Write-Ok "Node $(& node --version)"

if (-not (Test-Path (Join-Path $Root '.env'))) {
  Write-Warn '.env absent : création avec des valeurs locales aléatoires (non affichées).'
  if ((Invoke-Native 'node' @('scripts/init-env.mjs')) -ne 0) { Stop-WithError 'Création de .env impossible.' }
}
Write-Ok '.env présent'
New-Item -ItemType Directory -Force -Path $RunDir | Out-Null

# ---------------------------------------------------------------- MySQL et Mailpit
if (-not $NoDocker) {
  Write-Step 'Démarrage de MySQL 8.4 et Mailpit (Docker Compose)'
  if (-not (Test-Command 'docker')) { Stop-WithError 'Docker introuvable. Installer Docker Desktop ou utiliser -NoDocker avec un MySQL local.' }
  & docker info *> $null
  if ($LASTEXITCODE -ne 0) {
    $desktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
    if (Test-Path $desktop) {
      Write-Warn 'Moteur Docker arrêté : démarrage de Docker Desktop.'
      Start-Process -FilePath $desktop -WindowStyle Hidden | Out-Null
      $limit = (Get-Date).AddSeconds(120)
      do { Start-Sleep -Seconds 3; & docker info *> $null } until ($LASTEXITCODE -eq 0 -or (Get-Date) -gt $limit)
    }
    if ($LASTEXITCODE -ne 0) { Stop-WithError 'Le moteur Docker ne répond pas. Démarrer Docker Desktop puis relancer.' }
  }
  if ((Invoke-Native 'docker' @('compose', 'up', '-d', '--wait')) -ne 0) { Stop-WithError 'docker compose up a échoué (voir docker compose logs).' }
  Write-Ok 'MySQL et Mailpit en bonne santé'
  $ui = & docker compose --project-directory "$Root" port mailpit 8025 2>$null
  if ("$ui" -match ':(\d+)$') { $mailpitPort = [int]$Matches[1] }
  $mysql = & docker compose --project-directory "$Root" port mysql 3306 2>$null
  if ("$mysql" -notmatch '^127\.0\.0\.1:(\d+)$') { Stop-WithError 'Port local de MySQL non confirmé.' }
  $mysqlPort = [int]$Matches[1]

  if ($Mode -eq 'demo') {
    # Idempotent : crée la base de démonstration sur un volume initialisé avant son ajout.
    # Le script shell est transmis encodé en base64 : les identifiants restent dans les variables MYSQL_* du
    # conteneur et ne transitent ni par ce script ni en clair sur la ligne de commande.
    function Invoke-InMysql([string] $Shell) {
      $b64 = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes($Shell))
      Push-Location $Root
      try { & docker compose exec -T mysql sh -c "echo $b64 | base64 -d | sh" 2>$null } finally { Pop-Location }
    }
    Invoke-InMysql "MYSQL_PWD=`"`$MYSQL_ROOT_PASSWORD`" mysql -uroot -e `"CREATE DATABASE IF NOT EXISTS $DemoDatabase CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL PRIVILEGES ON $DemoDatabase.* TO '`$MYSQL_USER'@'%';`"" | Out-Null
    if ($LASTEXITCODE -ne 0) { Write-Warn "Création de $DemoDatabase non confirmée (elle existe peut-être déjà)." }
    if (-not $Seed -and -not $NoSeed) {
      # Ne jamais assimiler une erreur SQL ou une table sans comptes à une base neuve.
      $tables = Invoke-InMysql "MYSQL_PWD=`"`$MYSQL_PASSWORD`" mysql -u`"`$MYSQL_USER`" $DemoDatabase -N -e `"SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()`""
      if ($LASTEXITCODE -ne 0 -or "$tables".Trim() -notmatch '^\d+$') {
        Stop-WithError 'État de la base inconnu. Aucune réinitialisation. Vérifier MySQL et ses accès.'
      }
      if ([int]"$tables".Trim() -eq 0) {
        Write-Ok "Première installation sur $DemoDatabase sans aucune table. Initialisation du jeu fictif."
        $Seed = $true
      } else { Write-Ok "Base $DemoDatabase existante, données conservées." }
    }
  }
}
if ($Seed) { Write-Warn "Recréation de $DemoDatabase demandée. Les essais de cette démo seront effacés." }

# ---------------------------------------------------------------- backend
if (Test-StageJarBuild) {
  Write-Step 'Construction du backend (JAR absent, incomplet, ancien ou -Build)'
  # Construire uniquement le livrable. La recette clean verify utilise sa propre base de tests.
  $goals = @('-B', '-ntp', '-q', 'clean', 'compile', 'jar:jar', 'spring-boot:repackage')
  if ((Invoke-Native (Join-Path $Backend 'mvnw.cmd') $goals $Backend) -ne 0) {
    Stop-WithError 'Compilation Maven échouée.'
  }
  if (-not (Test-Path -LiteralPath $Jar)) { Stop-WithError 'JAR attendu introuvable.' }
  if (-not (Test-StageJarRunnable)) { Stop-WithError 'JAR incomplet après la construction. Fermer toute API lancée depuis backend\target, puis relancer.' }
  Write-Ok 'JAR construit'
}
if (Test-StageNodeInstall) {
  Write-Step 'Installation du frontend (dépendances absentes ou verrou plus récent)'
  if ((Invoke-Native 'npm.cmd' @('ci', '--no-audit', '--no-fund') $Frontend) -ne 0) {
    Stop-WithError 'npm ci a échoué.'
  }
}

$saved = @{}
function Set-ProcessVar([string] $Name, [string] $Value) {
  if (-not $saved.ContainsKey($Name)) { $saved[$Name] = [Environment]::GetEnvironmentVariable($Name, 'Process') }
  [Environment]::SetEnvironmentVariable($Name, $Value, 'Process')
}

try {
  $ErrorActionPreference = 'Stop'
  Set-ProcessVar 'STAGEENSA_HTTP_PORT' "$ApiPort"
  Set-ProcessVar 'STAGEENSA_APP_URL' "http://127.0.0.1:$WebPort"
  Set-ProcessVar 'SPRING_PROFILES_ACTIVE' $Mode
  Set-ProcessVar 'SERVER_ADDRESS' '127.0.0.1'
  if ($Mode -eq 'demo') {
    if (Test-Path -LiteralPath $AccountsFile) { Remove-Item -LiteralPath $AccountsFile -Force }
    if (-not $NoDocker) {
      # Le seed et le contrôle du schéma doivent cibler la même instance locale.
      Set-ProcessVar 'STAGEENSA_DB_HOST' '127.0.0.1'
      Set-ProcessVar 'STAGEENSA_DB_PORT' "$mysqlPort"
    }
    Set-ProcessVar 'STAGEENSA_DEMO_ACCOUNTS_FILE' $AccountsFile
    Set-ProcessVar 'STAGEENSA_DB_NAME' $DemoDatabase
    Set-ProcessVar 'STAGEENSA_DEMO_SEED' $(if ($Seed) { 'true' } else { 'false' })
    if (-not $env:STAGEENSA_MAIL_KEY) { Set-ProcessVar 'STAGEENSA_DEMO_MAIL_FALLBACK' (Get-StageMailFallback) }
  }
  $ragPython = Join-Path $Backend 'rag\.venv\Scripts\python.exe'
  if (-not $env:STAGEENSA_RAG_PYTHON -and (Test-Path $ragPython)) { Set-ProcessVar 'STAGEENSA_RAG_PYTHON' $ragPython }

  Write-Step "Démarrage du backend en mode $Mode sur le port $ApiPort"
  $backendProc = Start-Process -FilePath 'java' -ArgumentList '-jar', ('"' + $Jar + '"') -WorkingDirectory $Backend `
    -RedirectStandardOutput (Join-Path $RunDir 'backend.log') -RedirectStandardError (Join-Path $RunDir 'backend.err.log') `
    -WindowStyle Hidden -PassThru -ErrorAction Stop
  $script:Started += $backendProc

  Write-Step "Démarrage du frontend Vite sur le port $WebPort"
  Set-ProcessVar 'STAGEENSA_API' "http://127.0.0.1:$ApiPort"
  Set-ProcessVar 'STAGEENSA_DEMO_PASSWORD' ''
  Set-ProcessVar 'STAGEENSA_DEMO_MAIL_FALLBACK' ''
  $frontendProc = Start-Process -FilePath 'node' -ArgumentList ('"' + $Vite + '"'), '--host', '127.0.0.1', '--port', "$WebPort", '--strictPort' `
    -WorkingDirectory $Frontend -RedirectStandardOutput (Join-Path $RunDir 'frontend.log') `
    -RedirectStandardError (Join-Path $RunDir 'frontend.err.log') -WindowStyle Hidden -PassThru -ErrorAction Stop
  $script:Started += $frontendProc
  $state = [pscustomobject]@{
    backend = $backendProc.Id; backendStarted = "$($backendProc.StartTime.ToUniversalTime().Ticks)"
    frontend = $frontendProc.Id; frontendStarted = "$($frontendProc.StartTime.ToUniversalTime().Ticks)"
    apiPort = $ApiPort; webPort = $WebPort; mode = $Mode; database = $DemoDatabase
    docker = -not $NoDocker; mailpitPort = $mailpitPort
  }
  $state | ConvertTo-Json | Set-Content -LiteralPath $PidFile -Encoding UTF8
} catch {
  Stop-WithError 'Démarrage impossible. Vérifier Java, Node, la clé de démo Windows et les droits sur .run.'
} finally {
  foreach ($name in $saved.Keys) { [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process') }
  $ErrorActionPreference = 'Continue'
}

# ---------------------------------------------------------------- attente
Write-Step 'Attente des services et de la fin de l''initialisation'
$limit = (Get-Date).AddSeconds($TimeoutSeconds)
do {
  if ($backendProc.HasExited) { Stop-WithError 'Le backend s''est arrêté. Voir .run\backend.log et .run\backend.err.log.' }
  if ($frontendProc.HasExited) { Stop-WithError 'Vite arrêté. Voir .run\frontend.err.log.' }
  if (($Mode -ne 'demo' -or (Test-Path -LiteralPath $AccountsFile -PathType Leaf)) -and (Test-StageRunning $state)) {
    Write-Ok 'API et interface prêtes'
    $script:Started = @()
    Show-StageReady $state
    exit 0
  }
  Start-Sleep -Seconds 1
} while ((Get-Date) -lt $limit)
Stop-WithError "Services ou annuaire indisponibles après $TimeoutSeconds s. Voir les journaux dans .run."
