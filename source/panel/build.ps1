$ErrorActionPreference = 'Stop'
$jdk = "C:\Program Files\Java\jdk1.8.0_202\bin\javac.exe"
$aj  = "C:\android-build\android-sdk\platforms\android-33\android.jar"
$bt  = "C:\android-build\android-sdk\build-tools\33.0.3"
$ks  = "C:\ifaker_apk\k.jks"
$root = "C:\ifaker_panel"

Remove-Item "$root\classes" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory "$root\classes" | Out-Null
& $jdk -source 8 -target 8 -bootclasspath $aj -encoding UTF-8 -d "$root\classes" `
    (Get-ChildItem "$root\src" -Recurse -Filter *.java).FullName 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Remove-Item "$root\dex" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory "$root\dex" | Out-Null
$env:JAVA_HOME = "C:\Program Files\Java\jdk1.8.0_202"
& "$bt\d8.bat" --release --lib $aj --min-api 26 --output "$root\dex" `
    (Get-ChildItem "$root\classes" -Recurse -Filter *.class).FullName 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Remove-Item "$root\tmp.apk","$root\aligned.apk","$root\panel.apk" -Force -ErrorAction SilentlyContinue
& "$bt\aapt2.exe" link -I $aj --manifest "$root\AndroidManifest.xml" -o "$root\tmp.apk" 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw "aapt2 failed" }

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$root\tmp.apk", 'Update')
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$root\dex\classes.dex", "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
$zip.Dispose()

& "$bt\zipalign.exe" -f -p 4 "$root\tmp.apk" "$root\aligned.apk" 2>&1 | Out-Null
& "C:\android-build\jdk17\bin\java.exe" -jar "$bt\lib\apksigner.jar" sign `
    --ks $ks --ks-pass pass:android --key-pass pass:android --ks-key-alias a `
    --out "$root\panel.apk" "$root\aligned.apk" 2>&1 | Out-Null

Write-Output ("built: " + (Get-Item "$root\panel.apk").Length + " bytes, dex " + (Get-Item "$root\dex\classes.dex").Length)
