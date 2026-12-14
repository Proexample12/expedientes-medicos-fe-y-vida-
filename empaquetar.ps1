param([string]$WixHome = $env:WIX_HOME, [switch]$SinPruebas)
$ErrorActionPreference = 'Stop'
$raiz = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }
Set-Location -LiteralPath $raiz
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME/bin/jpackage.exe")) { throw 'Configure JAVA_HOME con un JDK 21.' }
if ($WixHome) { $env:PATH = $WixHome + ';' + $env:PATH }
if (-not (Get-Command candle.exe -ErrorAction SilentlyContinue) -or -not (Get-Command light.exe -ErrorAction SilentlyContinue)) { throw 'Configure WIX_HOME con la carpeta de WiX 3 (candle.exe y light.exe).' }
$version = '1.0.2'
$stage = Join-Path $raiz ('target/entrega-' + $version + '-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path "$stage/input","$stage/imagen","$stage/instalador" -Force | Out-Null
$argumentosMaven = @('-q','package','dependency:copy-dependencies','-DincludeScope=runtime',"-DoutputDirectory=$stage/input")
if ($SinPruebas) { $argumentosMaven += '-DskipTests' }
& "$raiz/mvnw.cmd" @argumentosMaven
if ($LASTEXITCODE -ne 0) { throw 'Falló la compilación o las pruebas.' }
Copy-Item -LiteralPath "$raiz/target/Expedientesfeyvida-1.0-SNAPSHOT.jar" -Destination "$stage/input"
if (Get-ChildItem -LiteralPath "$stage/input" -File | Where-Object Extension -NE '.jar') { throw 'La entrada del instalador debe contener únicamente JARs.' }

Add-Type -AssemblyName System.Drawing
$logo = [Drawing.Image]::FromFile("$raiz/src/main/resources/web/assets/logo-consultorio.jpg")
$bitmap = [Drawing.Bitmap]::new(256,256)
$g = [Drawing.Graphics]::FromImage($bitmap)
$g.Clear([Drawing.Color]::White)
$g.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$alto = [int](232 * $logo.Height / $logo.Width)
$g.DrawImage($logo,12,[int]((256-$alto)/2),232,$alto)
$png = [IO.MemoryStream]::new()
$bitmap.Save($png,[Drawing.Imaging.ImageFormat]::Png)
$bytes = $png.ToArray()
$writer = [IO.BinaryWriter]::new([IO.File]::Create("$stage/FeVida.ico"))
$writer.Write([uint16]0); $writer.Write([uint16]1); $writer.Write([uint16]1)
$writer.Write([byte]0); $writer.Write([byte]0); $writer.Write([byte]0); $writer.Write([byte]0)
$writer.Write([uint16]1); $writer.Write([uint16]32); $writer.Write([uint32]$bytes.Length); $writer.Write([uint32]22); $writer.Write($bytes)
$writer.Dispose(); $png.Dispose(); $g.Dispose(); $bitmap.Dispose(); $logo.Dispose()

& "$env:JAVA_HOME/bin/jlink.exe" --add-modules java.se,jdk.jsobject,jdk.unsupported,jdk.crypto.ec,jdk.localedata,jdk.xml.dom --strip-debug --no-header-files --no-man-pages --output "$stage/runtime"
if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar Java para el instalador.' }
& "$env:JAVA_HOME/bin/jpackage.exe" --type app-image --input "$stage/input" --dest "$stage/imagen" --name FeVida --app-version $version --main-jar Expedientesfeyvida-1.0-SNAPSHOT.jar --main-class com.fevida.expedientes.Launcher --icon "$stage/FeVida.ico" --vendor 'Consultorio Médico Fe y Vida' --description 'Expedientes clínicos del Consultorio Médico Fe y Vida' --java-options '-Dexpedientes.instalada=true' --runtime-image "$stage/runtime"
if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la aplicación.' }
# Mantener nombre, carpeta e identidad de actualización de las versiones ya instaladas.
& "$env:JAVA_HOME/bin/jpackage.exe" --type msi --app-image "$stage/imagen/FeVida" --dest "$stage/instalador" --name FeVida --app-version $version --vendor 'Consultorio Médico Fe y Vida' --description 'Expedientes clínicos del Consultorio Médico Fe y Vida' --icon "$stage/FeVida.ico" --win-per-user-install --win-menu --win-menu-group 'Fe y Vida' --win-shortcut --win-dir-chooser --install-dir FeVida --win-upgrade-uuid a7088c82-3b4a-4b54-9a55-9f60fe8e6b18 --temp "$stage/temporal" --verbose *> "$stage/empaquetado.log"
if ($LASTEXITCODE -ne 0) { Get-Content "$stage/empaquetado.log" -Tail 20; throw 'No se pudo generar el MSI.' }
$stage | Set-Content -LiteralPath "$raiz/target/ultimo-empaquetado.txt"
Get-Item "$stage/instalador/FeVida-$version.msi" | Select-Object FullName,Length
