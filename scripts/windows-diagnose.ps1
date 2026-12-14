$ErrorActionPreference = 'Continue'
Write-Output '=== ECOOffice: inventario de desarrollo ==='
foreach ($name in @('git','java','javac','rustc','cargo','rustup','adb','sdkmanager','gradle','keytool')) {
  $cmd = Get-Command $name -ErrorAction SilentlyContinue
  if ($cmd) { Write-Output "$name : $($cmd.Source)" } else { Write-Output "$name : no encontrado en PATH" }
}
$roots = @($env:ANDROID_HOME,$env:ANDROID_SDK_ROOT,"$env:LOCALAPPDATA\Android\Sdk") | Where-Object { $_ } | Select-Object -Unique
foreach ($root in $roots) {
 if (Test-Path $root) {
  Write-Output "SDK: $root"
  foreach ($sub in @('platforms','build-tools','ndk','cmdline-tools')) {
   Get-ChildItem (Join-Path $root $sub) -Directory -ErrorAction SilentlyContinue | ForEach-Object { Write-Output "$sub : $($_.Name)" }
  }
  $adb = Join-Path $root 'platform-tools\adb.exe'
  if (Test-Path $adb) { & $adb version }
 }
}
if (Get-Command rustup -ErrorAction SilentlyContinue) { rustup target list --installed }
if (Get-Command java -ErrorAction SilentlyContinue) { java -version 2>&1 | ForEach-Object { "$_" } }
Write-Output 'No se instalaron paquetes ni se leyeron claves privadas.'
