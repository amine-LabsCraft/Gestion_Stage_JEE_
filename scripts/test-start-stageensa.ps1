# Exécuter avec Windows PowerShell 5.1 ou PowerShell 7. Aucune lecture de la configuration du dépôt.
$ErrorActionPreference = 'Stop'
$launcher = Join-Path (Split-Path -Parent $PSScriptRoot) 'docs\start-stageensa.ps1'
$testRoot = Join-Path ([IO.Path]::GetTempPath()) ('StageENSA essai ' + [IO.Path]::GetRandomFileName())
$originalSecret = $env:STAGEENSA_DEMO_PASSWORD
$script:Checks = 0
function Assert-Stage([bool] $Condition, [string] $Label) {
  if (-not $Condition) { throw "Échec du contrôle $Label" }
  $script:Checks++
  Write-Host "OK · $Label"
}
function New-StageFixture {
  $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
  try { $data = New-Object byte[] 24; $rng.GetBytes($data); return [Convert]::ToBase64String($data) }
  finally { $rng.Dispose() }
}
function Test-StageSame([string] $Left, [string] $Right) {
  if ($Left.Length -ne $Right.Length) { return $false }
  $diff = 0
  for ($i=0; $i -lt $Left.Length; $i++) { $diff = $diff -bor ([int]$Left[$i] -bxor [int]$Right[$i]) }
  return $diff -eq 0
}
try {
  $copy = Join-Path $testRoot 'docs\start-stageensa.ps1'
  [IO.Directory]::CreateDirectory((Split-Path -Parent $copy)) | Out-Null
  Copy-Item -LiteralPath $launcher -Destination $copy
  . $copy
  $ErrorActionPreference = 'Stop'
  $fixture = New-StageFixture
  $other = New-StageFixture
  $override = New-StageFixture
  $env:STAGEENSA_DEMO_PASSWORD = $null
  $sample = @("STAGEENSA_DB_PASSWORD=$other", "STAGEENSA_DEMO_PASSWORD_EXTRA=$other",
    "# STAGEENSA_DEMO_PASSWORD=$other", "STAGEENSA_DEMO_PASSWORD=$fixture", "STAGEENSA_SMTP_PASSWORD=$other")
  [IO.File]::WriteAllLines((Join-Path $testRoot '.env'), [string[]]$sample)
  $found = @(Get-StageDemoPassword *>&1)
  Assert-Stage ($found.Count -eq 1 -and (Test-StageSame $found[0] $fixture)) 'seule la clé exacte du fichier synthétique est lue'
  $env:STAGEENSA_DEMO_PASSWORD = $override
  Assert-Stage (Test-StageSame (Get-StageDemoPassword) $override) 'priorité à la variable du processus'

  $fake = [pscustomobject]@{mode='demo'; apiPort=0}
  foreach ($configuration in 'dev','prod','demo') {
    $Mode = $configuration
    $HideAccounts = $Mode -eq 'demo'
    $output = @(Show-StageAccounts $fake *>&1)
    Assert-Stage ($output.Count -eq 0 -and -not (Get-StageDemoPassword)) "aucun affichage $Mode (masquage $HideAccounts)"
  }
  $Mode = 'demo'
  $HideAccounts = $false
  [IO.Directory]::CreateDirectory($RunDir) | Out-Null
  $sampleRows = foreach ($entryType in 'COORDINATEUR','ENSEIGNANT','RESPONSABLE','TUTEUR','ETUDIANT') {
    [pscustomobject]@{type=$entryType; nom='Fictif'; adresse="$entryType@stageensa.example"; etat='ACTIF'; contexte='Exemple'}
  }
  $sampleRows += [pscustomobject]@{type='ETUDIANT'; nom='Inactif'; adresse='inactif@stageensa.example'; etat='DESACTIVE'; contexte='Essai'}
  $sampleRows += [pscustomobject]@{type='TUTEUR'; nom='Invité'; adresse='invite@stageensa.example'; etat='INVITATION'; contexte='Essai'}
  $sampleRows | ConvertTo-Json | Set-Content -LiteralPath $AccountsFile -Encoding UTF8
  # Doubles locaux. Les cinq vraies sessions sont contrôlées séparément avec le profil demo et MySQL.
  function Test-StagePortOwner { return $true }
  function Test-StageLogin { return $true }
  $output = (Show-StageAccounts $fake *>&1 | Out-String -Width 4096)
  Assert-Stage ($output.Contains($override) -and -not $output.Contains($fixture) -and -not $output.Contains($other)) 'aucune autre valeur dans la sortie'
  Assert-Stage (([regex]::Matches($output, 'connexion vérifiée')).Count -eq 5) 'cinq profils de départ'
  $excluded = ($output -split '\r?\n' | Where-Object { $_ -match 'inactif@|invite@' })
  Assert-Stage ($excluded.Count -eq 2 -and -not ($excluded -join '').Contains($override)) 'désactivation et invitation sans mot de passe'
  function Test-StageLogin { return $false }
  $output = (Show-StageAccounts $fake *>&1 | Out-String -Width 4096)
  Assert-Stage (-not $output.Contains($override) -and $output.Contains('-Seed efface')) 'échec de connexion signalé sans réinitialisation'

  $pom = Join-Path $Backend 'pom.xml'
  $source = Join-Path $Backend 'src\main\java\test\Exemple.java'
  $lock = Join-Path $Frontend 'package-lock.json'
  $marker = Join-Path $Frontend 'node_modules\.package-lock.json'
  foreach ($file in $pom,$source,$Vite,$lock,$marker) {
    [IO.Directory]::CreateDirectory((Split-Path -Parent $file)) | Out-Null
    [IO.File]::WriteAllText($file, '')
  }
  Assert-Stage (Test-StageJarBuild) 'JAR absent'
  [IO.Directory]::CreateDirectory((Split-Path -Parent $Jar)) | Out-Null
  Add-Type -AssemblyName System.IO.Compression
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  function New-StageJar([string] $Manifest) {
    if (Test-Path -LiteralPath $Jar) { Remove-Item -LiteralPath $Jar -Force }
    $zip = [IO.Compression.ZipFile]::Open($Jar, [IO.Compression.ZipArchiveMode]::Create)
    try {
      $writer = New-Object IO.StreamWriter($zip.CreateEntry('META-INF/MANIFEST.MF').Open())
      try { $writer.Write($Manifest) } finally { $writer.Dispose() }
    } finally { $zip.Dispose() }
  }
  [IO.File]::WriteAllText($Jar, '')
  Assert-Stage (Test-StageJarBuild) 'JAR vide ou illisible'
  New-StageJar "Manifest-Version: 1.0`r`nImplementation-Title: StageENSA`r`n"
  Assert-Stage (Test-StageJarBuild) 'JAR récent mais sans classe principale'
  New-StageJar "Manifest-Version: 1.0`r`nMain-Class: exemple.Lanceur`r`n"
  $stamp = [IO.File]::GetLastWriteTimeUtc($Jar)
  Assert-Stage (-not (Test-StageJarBuild)) 'JAR à jour'
  [IO.File]::SetLastWriteTimeUtc($source,$stamp.AddMinutes(1))
  Assert-Stage (Test-StageJarBuild) 'source plus récente que le JAR'
  [IO.File]::SetLastWriteTimeUtc($source,$stamp.AddMinutes(-1))
  [IO.File]::SetLastWriteTimeUtc($pom,$stamp.AddMinutes(1))
  Assert-Stage (Test-StageJarBuild) 'pom.xml plus récent que le JAR'
  Assert-Stage (-not (Test-StageNodeInstall)) 'dépendances à jour'
  [IO.File]::SetLastWriteTimeUtc($lock,$stamp.AddMinutes(1))
  Assert-Stage (Test-StageNodeInstall) 'verrou npm plus récent'
  Write-Host "$script:Checks contrôles réussis sur PowerShell $($PSVersionTable.PSVersion)."
} finally {
  $env:STAGEENSA_DEMO_PASSWORD = $originalSecret
  $directory = Get-Item -LiteralPath $testRoot -ErrorAction SilentlyContinue
  if ($directory -and $directory.Parent.FullName -eq [IO.Path]::GetTempPath().TrimEnd('\') -and
      $directory.Name.StartsWith('StageENSA essai ') -and -not $directory.LinkType) {
    Remove-Item -LiteralPath $directory.FullName -Recurse -Force
  }
}
