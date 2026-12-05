$ErrorActionPreference = 'Stop'
$adb = 'D:\Android\Sdk\platform-tools\adb.exe'
Push-Location $PSScriptRoot
try {
    $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
    & .\gradlew.bat installDebug installDebugAndroidTest --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo instalar la app de prueba.' }
    New-Item -ItemType Directory -Path 'evidencias' -Force | Out-Null
    foreach ($lux in @(5, 50)) {
        & $adb -e emu sensor set light $lux
        $salida = & $adb -e shell am instrument -w -e class com.example.recetario.SensorLuzTest -e luxEsperados $lux com.example.recetario.test/androidx.test.runner.AndroidJUnitRunner
        $salida | Write-Output
        if (($salida -join "`n") -notmatch 'OK \(1 test\)') { throw "Falló la prueba con $lux lux." }
    }
    & $adb -e pull /sdcard/Android/data/com.example.recetario/files/inicio_oscuro.png evidencias/inicio_oscuro.png
    & $adb -e pull /sdcard/Android/data/com.example.recetario/files/inicio_claro.png evidencias/inicio_claro.png
} finally {
    & $adb -e emu sensor set light 50
    Pop-Location
}
