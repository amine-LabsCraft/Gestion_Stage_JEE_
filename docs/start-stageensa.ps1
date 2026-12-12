<#
.SYNOPSIS
  Lance StageENSA en local : MySQL et Mailpit (Docker Compose), backend Spring Boot, frontend React (Vite).

.DESCRIPTION
  Le script ne lit, n'affiche et ne copie aucun secret. Docker Compose et Spring Boot lisent eux-mêmes
  le fichier .env de la racine. S'il manque, le script le crée avec scripts/init-env.mjs (valeurs aléatoires
  locales, jamais affichées). Les journaux et les identifiants de processus vont dans .run/ (ignoré par Git).
  Les variables d'environnement modifiées pour les processus lancés sont restaurées à la fin.

.EXAMPLE
  .\docs\start-stageensa.ps1                  # démonstration (base stageensa_demo), seed si la base est vide
  .\docs\start-stageensa.ps1 -Seed            # démonstration, base recréée avec le jeu fictif
  .\docs\start-stageensa.ps1 -Mode dev        # base de travail stageensa, sans jeu de démonstration
  .\docs\start-stageensa.ps1 -Build           # recompile le jar avant le lancement
  .\docs\start-stageensa.ps1 -Status          # état des services
  .\docs\start-stageensa.ps1 -Stop            # arrête frontend, backend et conteneurs (données conservées)
#>
[CmdletBinding()]
param(
  [ValidateSet('demo', 'dev')] [string] $Mode = 'demo',
  [switch] $Seed,
  [switch] $NoSeed,
  [switch] $Build,
  [switch] $NoDocker,
  [switch] $NoBrowser,
  [switch] $Stop,
  [switch] $KeepDocker,
  [switch] $Status,
  [int] $ApiPort = 8080,
  [int] $WebPort = 5173,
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

function Write-Step([string] $Text) { Write-Host "`n==> $Text" -ForegroundColor Cyan }
function Write-Ok([string] $Text) { Write-Host "    OK  $Text" -ForegroundColor Green }
function Write-Warn([string] $Text) { Write-Host "    !   $Text" -ForegroundColor Yellow }
$script:Started = @()
function Stop-WithError([string] $Text) {
  Write-Host "`nERREUR : $Text" -ForegroundColor Red
  # Un échec ne laisse aucun processus lancé par ce script.
  foreach ($id in $script:Started) {
    if (Get-Process -Id $id -ErrorAction SilentlyContinue) { & taskkill.exe /PID $id /T /F *> $null }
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
  if (Test-Path $PidFile) { return Get-Content $PidFile -Raw | ConvertFrom-Json }
  return $null
}

function Show-Status {
  Write-Step 'État des services StageENSA'
  $pids = Read-Pids
  foreach ($name in 'backend', 'frontend') {
    $id = $null
    if ($pids) { $id = $pids.$name }
    if ($id -and (Get-Process -Id $id -ErrorAction SilentlyContinue)) { Write-Ok "$name (PID $id)" }
    else { Write-Warn "$name arrêté" }
  }
  if ($pids) {
    if (Test-PortListening $pids.apiPort) { Write-Ok "API sur le port $($pids.apiPort)" } else { Write-Warn "port API $($pids.apiPort) libre" }
    if (Test-PortListening $pids.webPort) { Write-Ok "interface sur le port $($pids.webPort)" } else { Write-Warn "port web $($pids.webPort) libre" }
  }
  if (Test-Command 'docker') { Invoke-Native 'docker' @('compose', 'ps') | Out-Null }
}

# ---------------------------------------------------------------- arrêt et état
if ($Status) { Show-Status; exit 0 }

if ($Stop) {
  Write-Step 'Arrêt de StageENSA'
  $pids = Read-Pids
  if ($pids) {
    foreach ($name in 'frontend', 'backend') {
      $id = $pids.$name
      if ($id) { Stop-Tree ([int] $id); Write-Ok "$name arrêté (PID $id)" }
    }
    Remove-Item $PidFile -Force
  } else {
    Write-Warn 'Aucun processus enregistré dans .run/pids.json.'
  }
  if (-not $KeepDocker -and (Test-Command 'docker')) {
    $code = Invoke-Native 'docker' @('compose', 'stop')
    if ($code -eq 0) { Write-Ok 'conteneurs MySQL et Mailpit arrêtés (volumes conservés)' }
  }
  exit 0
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
Write-Ok '.env présent (contenu non lu par ce script)'

foreach ($port in $ApiPort, $WebPort) {
  if (Test-PortListening $port) {
    Stop-WithError "Le port $port est déjà utilisé. Lancer '.\docs\start-stageensa.ps1 -Status' ou choisir -ApiPort / -WebPort."
  }
}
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
      Start-Process $desktop | Out-Null
      $limit = (Get-Date).AddSeconds(120)
      do { Start-Sleep -Seconds 3; & docker info *> $null } until ($LASTEXITCODE -eq 0 -or (Get-Date) -gt $limit)
    }
    if ($LASTEXITCODE -ne 0) { Stop-WithError 'Le moteur Docker ne répond pas. Démarrer Docker Desktop puis relancer.' }
  }
  if ((Invoke-Native 'docker' @('compose', 'up', '-d', '--wait')) -ne 0) { Stop-WithError 'docker compose up a échoué (voir docker compose logs).' }
  Write-Ok 'MySQL et Mailpit en bonne santé'

  if ($Mode -eq 'demo') {
    if ($DemoDatabase -notmatch '^[A-Za-z0-9_]+_demo$') { Stop-WithError 'Le nom de la base de démonstration doit se terminer par _demo.' }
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
    $count = Invoke-InMysql "MYSQL_PWD=`"`$MYSQL_PASSWORD`" mysql -u`"`$MYSQL_USER`" -N -e `"SELECT COUNT(*) FROM $DemoDatabase.account`""
    if (-not $Seed -and -not $NoSeed) {
      if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace("$count") -or [int]"$count".Trim() -eq 0) {
        Write-Warn "Base $DemoDatabase vide : le jeu de démonstration sera créé (-Seed implicite)."
        $Seed = $true
      } else {
        Write-Ok "Base $DemoDatabase déjà remplie ($("$count".Trim()) comptes) : données conservées."
      }
    }
  }
}

# ---------------------------------------------------------------- backend
if ($Build -or -not (Test-Path $Jar)) {
  Write-Step 'Compilation du backend (Maven Wrapper, tests ignorés pour le lancement)'
  if ((Invoke-Native (Join-Path $Backend 'mvnw.cmd') @('-B', '-ntp', '-q', 'package', '-DskipTests') $Backend) -ne 0) {
    Stop-WithError 'Compilation Maven échouée.'
  }
  Write-Ok "jar construit : backend\target\stageensa-1.0.0.jar"
}

$saved = @{}
function Set-ProcessVar([string] $Name, [string] $Value) {
  if (-not $saved.ContainsKey($Name)) { $saved[$Name] = [Environment]::GetEnvironmentVariable($Name, 'Process') }
  [Environment]::SetEnvironmentVariable($Name, $Value, 'Process')
}

try {
  Set-ProcessVar 'STAGEENSA_HTTP_PORT' "$ApiPort"
  Set-ProcessVar 'STAGEENSA_APP_URL' "http://127.0.0.1:$WebPort"
  if ($Mode -eq 'demo') {
    Set-ProcessVar 'SPRING_PROFILES_ACTIVE' 'demo'
    Set-ProcessVar 'STAGEENSA_DB_NAME' $DemoDatabase
    Set-ProcessVar 'STAGEENSA_DEMO_SEED' $(if ($Seed) { 'true' } else { 'false' })
  }
  $ragPython = Join-Path $Backend 'rag\.venv\Scripts\python.exe'
  if (-not $env:STAGEENSA_RAG_PYTHON -and (Test-Path $ragPython)) { Set-ProcessVar 'STAGEENSA_RAG_PYTHON' $ragPython }

  $seedText = ''
  if ($Mode -eq 'demo') { if ($Seed) { $seedText = ', jeu de démonstration recréé' } else { $seedText = ', données conservées' } }
  Write-Step "Démarrage du backend (mode $Mode$seedText), port $ApiPort"
  $backendLog = Join-Path $RunDir 'backend.log'
  $backendErr = Join-Path $RunDir 'backend.err.log'
  $backendProc = Start-Process -FilePath 'java' -ArgumentList '-jar', "`"$Jar`"" -WorkingDirectory $Backend `
    -RedirectStandardOutput $backendLog -RedirectStandardError $backendErr -WindowStyle Hidden -PassThru -ErrorAction Stop
  $script:Started += $backendProc.Id

  Write-Step "Démarrage du frontend (Vite), port $WebPort"
  if (-not (Test-Path (Join-Path $Frontend 'node_modules'))) {
    Write-Warn 'node_modules absent : npm ci'
    if ((Invoke-Native 'npm.cmd' @('ci', '--no-audit', '--no-fund') $Frontend) -ne 0) { Stop-WithError 'npm ci a échoué.' }
  }
  Set-ProcessVar 'STAGEENSA_API' "http://127.0.0.1:$ApiPort"
  $frontendProc = Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', 'npm.cmd', 'run', 'dev', '--', '--port', "$WebPort", '--strictPort' `
    -WorkingDirectory $Frontend -RedirectStandardOutput (Join-Path $RunDir 'frontend.log') `
    -RedirectStandardError (Join-Path $RunDir 'frontend.err.log') -WindowStyle Hidden -PassThru -ErrorAction Stop
  $script:Started += $frontendProc.Id
}
finally {
  foreach ($name in $saved.Keys) { [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process') }
}

@{ backend = $backendProc.Id; frontend = $frontendProc.Id; apiPort = $ApiPort; webPort = $WebPort; mode = $Mode } |
  ConvertTo-Json | Set-Content -Path $PidFile -Encoding utf8

# ---------------------------------------------------------------- attente
Write-Step 'Attente de la disponibilité'
$limit = (Get-Date).AddSeconds($TimeoutSeconds)
$apiUp = $false
while (-not $apiUp -and (Get-Date) -lt $limit) {
  if ($backendProc.HasExited) { Stop-WithError "Le backend s'est arrêté. Voir .run\backend.log et .run\backend.err.log." }
  try {
    $r = Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:$ApiPort/actuator/health" -TimeoutSec 3
    $apiUp = $r.StatusCode -eq 200
  } catch { Start-Sleep -Seconds 2 }
}
if (-not $apiUp) { Stop-WithError "API indisponible après $TimeoutSeconds s. Voir .run\backend.log." }
Write-Ok "API prête : http://127.0.0.1:$ApiPort/actuator/health"

if ($Mode -eq 'demo' -and $Seed) {
  $seedDone = ': base \S+ recr'   # ligne « Démo : base … recréée en … ms » du DemoSeeder
  while ((Get-Date) -lt $limit -and -not (Select-String -Path $backendLog -Encoding UTF8 -Pattern $seedDone -Quiet)) {
    if ($backendProc.HasExited) { Stop-WithError 'Le backend s''est arrêté pendant le seed. Voir .run\backend.log.' }
    Start-Sleep -Seconds 2
  }
  $line = Select-String -Path $backendLog -Encoding UTF8 -Pattern $seedDone | Select-Object -Last 1
  if ($line) { Write-Ok ($line.Line -replace '^.*DemoSeeder\s*:\s*', '') } else { Write-Warn 'Fin du seed non observée dans le journal.' }
}

$webUp = $false
while (-not $webUp -and (Get-Date) -lt $limit) {
  if ($frontendProc.HasExited) { Stop-WithError "Le frontend s'est arrêté. Voir .run\frontend.log et .run\frontend.err.log." }
  try { $webUp = (Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:$WebPort/" -TimeoutSec 3).StatusCode -eq 200 }
  catch { Start-Sleep -Seconds 1 }
}
if (-not $webUp) { Stop-WithError "Interface indisponible après $TimeoutSeconds s. Voir .run\frontend.log." }
Write-Ok "Interface prête : http://127.0.0.1:$WebPort"

Write-Host ''
Write-Host 'StageENSA est lancé.' -ForegroundColor Green
Write-Host "  Application      http://127.0.0.1:$WebPort"
Write-Host "  API (Swagger)    http://127.0.0.1:$ApiPort/api/v1/docs"
Write-Host "  OpenAPI (JSON)   http://127.0.0.1:$ApiPort/api/v1/openapi"
if (-not $NoDocker) { Write-Host '  Mailpit          http://127.0.0.1:8025 (port défini par STAGEENSA_MAILPIT_UI_PORT)' }
Write-Host "  Journaux         $RunDir"
if ($Mode -eq 'demo') { Write-Host '  Comptes          docs\DEMONSTRATION.md (mot de passe : STAGEENSA_DEMO_PASSWORD de .env)' }
Write-Host '  Arrêt            .\docs\start-stageensa.ps1 -Stop'
if (-not $NoBrowser) { Start-Process "http://127.0.0.1:$WebPort" | Out-Null }
