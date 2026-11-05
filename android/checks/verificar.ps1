$ErrorActionPreference = 'Stop'
$android = Split-Path -Parent $PSScriptRoot
$salida = Join-Path $android 'build/checks'
New-Item -ItemType Directory -Force $salida | Out-Null
$java = Join-Path $android 'app/src/main/java/com/topspin4/recomp'
& javac -encoding UTF-8 -d $salida (Join-Path $java 'Archivos.java') (Join-Path $java 'TitleUpdate1.java') (Join-Path $PSScriptRoot 'StfsCheck.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& java -ea -cp $salida com.topspin4.recomp.StfsCheck $salida
exit $LASTEXITCODE
