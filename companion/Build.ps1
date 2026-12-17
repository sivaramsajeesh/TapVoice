param([Parameter(Mandatory=$true)][string]$Jdk,[Parameter(Mandatory=$true)][string]$PdfBox,[Parameter(Mandatory=$true)][string]$Zxing,[Parameter(Mandatory=$true)][string]$Out)
$ErrorActionPreference='Stop'
if((Get-FileHash $PdfBox).Hash -ne 'F6B3A80C39747FF0EF5D06708BC03882152403DE58DBEF4A1FBFFBEE568ECEB1' -or (Get-FileHash $Zxing).Hash -ne '8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82'){throw 'Dependency checksum mismatch'}
$src="$PSScriptRoot/../app/src/main/java/in/tapvoice/app"
New-Item -ItemType Directory -Force "$Out/lib","$Out/classes" | Out-Null
Copy-Item "$Jdk/LICENSE","$Jdk/ASSEMBLY_EXCEPTION","$Jdk/ADDITIONAL_LICENSE_INFO" $Out
Copy-Item $PdfBox "$Out/lib/pdfbox-app-3.0.8.jar"
Copy-Item $Zxing "$Out/lib/core-3.5.3.jar"
Copy-Item "$PSScriptRoot/TapVoice.cmd","$PSScriptRoot/README.txt" $Out
& "$Jdk/bin/javac.exe" -encoding UTF-8 -cp "$Out/lib/*" -d "$Out/classes" "$src/CareLink.java" "$src/Pairing.java" "$PSScriptRoot/Viewer.java" "$PSScriptRoot/ViewerTest.java"
if($LASTEXITCODE){throw 'Compilation failed'}
if(!(Test-Path "$Out/runtime")){
& "$Jdk/bin/jlink.exe" --add-modules java.base,java.desktop,java.logging,java.xml,java.naming,java.management,jdk.crypto.ec,jdk.unsupported,jdk.charsets,jdk.localedata --strip-debug --no-header-files --no-man-pages --compress=2 --output "$Out/runtime"
if($LASTEXITCODE){throw 'Runtime creation failed'}
}
