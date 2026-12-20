# Đăng ký Google Drive cho Smart Finance (chạy một lần trên máy tính của nhà phát triển).
# Tự làm: đọc SHA-1 của khoá ký, chép sẵn vào clipboard, mở đúng từng trang Google Cloud;
# nếu máy có gcloud thì tự tạo dự án + bật Drive API. Google không có API để tự tạo OAuth client Android,
# nên 2 bước "màn hình xin quyền" và "tạo client" vẫn cần bạn bấm trên trang web (đã mở sẵn, chỉ cần dán).
# Chạy:  powershell -ExecutionPolicy Bypass -File tools\google-drive-setup.ps1 [-Release] [-ProjectId ten-du-an]
param([switch]$Release, [string]$ProjectId = "smart-finance-" + (Get-Random -Minimum 1000 -Maximum 9999))
$ErrorActionPreference = "Stop"
$Package = "vn.smartfinance"
$Root = Split-Path $PSScriptRoot -Parent

function Find-Keytool {
    $candidates = @("$env:JAVA_HOME\bin\keytool.exe", "C:\Android\jdk-17\bin\keytool.exe",
        "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe")
    foreach ($c in $candidates) { if ($c -and (Test-Path $c)) { return $c } }
    $cmd = Get-Command keytool -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "Không tìm thấy keytool (JDK). Đặt JAVA_HOME tới JDK 17 rồi chạy lại."
}

function Get-Sha1([string]$Store, [string]$Alias, [string]$Pass) {
    $out = & (Find-Keytool) -list -v -keystore $Store -alias $Alias -storepass $Pass 2>$null
    $line = $out | Where-Object { $_ -match "SHA1:\s*([0-9A-F:]{59})" } | Select-Object -First 1
    if (-not $line) { throw "Không đọc được SHA-1 từ $Store" }
    return ([regex]::Match($line, "[0-9A-F:]{59}")).Value
}

function Read-SigningSha1 {
    if (-not $Release) {
        $debug = Join-Path $env:USERPROFILE ".android\debug.keystore"
        if (-not (Test-Path $debug)) { throw "Chưa có $debug — build bản debug một lần (gradlew assembleDebug) rồi chạy lại." }
        return Get-Sha1 $debug "androiddebugkey" "android"
    }
    $propsFile = Join-Path $Root "keystore.properties"
    if (-not (Test-Path $propsFile)) { throw "Chưa có keystore.properties (xem BUILD_APK.md)." }
    $p = @{}
    Get-Content $propsFile | Where-Object { $_ -match "^\s*([^#=]+?)\s*=\s*(.*)$" } | ForEach-Object { $p[$Matches[1]] = $Matches[2] }
    return Get-Sha1 (Join-Path $Root $p.storeFile) $p.keyAlias $p.storePassword
}

function Step([int]$n, [string]$text, [string]$url) {
    Write-Host ""
    Write-Host "[$n] $text" -ForegroundColor Cyan
    if ($url) { Start-Process $url }
    Read-Host "    Xong bước này thì nhấn Enter"
}

$sha1 = Read-SigningSha1
Set-Clipboard -Value $sha1
Write-Host "Tên gói : $Package"
Write-Host "SHA-1   : $sha1   (đã chép vào clipboard)" -ForegroundColor Green

$gcloud = Get-Command gcloud -ErrorAction SilentlyContinue
if ($gcloud) {
    Write-Host "Có gcloud: tự tạo dự án $ProjectId và bật Google Drive API..."
    & gcloud projects create $ProjectId --name "Smart Finance"
    & gcloud services enable drive.googleapis.com --project $ProjectId
    $q = "?project=$ProjectId"
} else {
    $q = ""
    Step 1 "Tạo dự án (đặt tên bất kỳ, vd Smart Finance) rồi chọn dự án đó ở góc trên." "https://console.cloud.google.com/projectcreate"
    Step 2 "Bấm ENABLE để bật Google Drive API cho dự án." "https://console.cloud.google.com/apis/library/drive.googleapis.com"
}
Step 3 "Màn hình xin quyền: bấm Get started, điền tên app + email của bạn, chọn External." "https://console.cloud.google.com/auth/branding$q"
Step 4 "Audience → Test users → Add users: thêm email Google bạn dùng trên điện thoại." "https://console.cloud.google.com/auth/audience$q"
Set-Clipboard -Value $sha1
Step 5 "Create client → loại Android → Package name: $Package → SHA-1: dán (Ctrl+V) → Create." "https://console.cloud.google.com/auth/clients/create$q"
Write-Host ""
Write-Host "Xong. Đợi 5 phút rồi mở app → Cài đặt → Đăng nhập Google." -ForegroundColor Green
if (-not $Release) { Write-Host "Khi phát hành bản release: chạy lại với -Release để thêm client cho khoá release." }
