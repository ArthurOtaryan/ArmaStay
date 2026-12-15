<#
"Подготовить демо" перед показом (PRD-5): то же, что кнопка в админке.
Работает только с локальным бэкендом в профиле dev. Удаляет брони, маршруты и избранное демо-аккаунтов,
чужие данные не меняет. Запуск из папки "Hotel Booking":
    powershell -ExecutionPolicy Bypass -File scripts\demo_reset.ps1
Сначала показывает базу и сколько строк удалится. Без точного имени базы сервер ничего не изменит;
пропустить этот шаг нельзя.
#>
param(
    [ValidatePattern('^http://(localhost|127\.0\.0\.1):\d+$')]
    [string]$BaseUrl = 'http://localhost:4040',
    [string]$Email = 'seed.admin01@armastay.local',
    # Публичный пароль демо-аккаунтов из README. Другой пароль - через переменную окружения DEMO_ADMIN_PASSWORD.
    [string]$Password = $(if ($env:DEMO_ADMIN_PASSWORD) { $env:DEMO_ADMIN_PASSWORD } else { 'Test1234!' })
)
$ErrorActionPreference = 'Stop'

function Invoke-Api([string]$Method, [string]$Path, $Headers, [string]$Body) {
    $request = @{ Method = $Method; Uri = "$BaseUrl$Path"; UseBasicParsing = $true; TimeoutSec = 180 }
    if ($Headers) { $request.Headers = $Headers }
    if ($Body) { $request.Body = [Text.Encoding]::UTF8.GetBytes($Body); $request.ContentType = 'application/json; charset=utf-8' }
    $response = Invoke-WebRequest @request
    # PowerShell 5.1 reads JSON without a charset as Latin-1.
    $response.RawContentStream.Position = 0
    (New-Object IO.StreamReader($response.RawContentStream, [Text.Encoding]::UTF8)).ReadToEnd() | ConvertFrom-Json
}

try {
    $login = Invoke-Api 'POST' '/auth/login' $null (@{ email = $Email; password = $Password } | ConvertTo-Json)
    $headers = @{ Authorization = "Bearer $($login.token)" }
    $preview = (Invoke-Api 'GET' '/admin/demo/preview' $headers $null).data
    if (-not $preview.database) { throw 'сервер не сообщил имя базы' }
} catch {
    Write-Host "Сброс недоступен: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host 'Проверьте: бэкенд запущен в профиле dev, DEMO_RESET_ENABLED не false, демо-админ существует.'
    exit 1
}

$kinds = @{
    cases = 'Случаи защиты событием'
    signals = 'Сигналы броней'
    routeLegs = 'Этапы маршрутов'
    routeSteps = 'Шаги истории маршрутов'
    routes = 'Маршруты'
    bookings = 'Брони'
    favorites = 'Избранное'
    prices = 'Рекомендации и решения по ценам'
    blocks = 'Закрытые даты'
    disputes = 'Споры по отзывам'
    decisions = 'Решения о доверии к отзывам'
    bursts = 'Волны отзывов'
    overrides = 'Снятые флаги честности'
    events = 'Демо-события'
    reviews = 'Лишние отзывы демо-гостей'
}
Write-Host "Сервер: $BaseUrl"
Write-Host "База данных: $($preview.database)" -ForegroundColor Yellow
Write-Host "Будет удалено строк без возможности восстановления: $($preview.total)"
foreach ($row in $preview.rows.PSObject.Properties) {
    if ($row.Value -gt 0) {
        $label = $kinds[$row.Name]
        if (-not $label) { $label = $row.Name }
        Write-Host "  ${label}: $($row.Value)"
    }
}
if ($preview.testPayments -gt 0) { Write-Host "Тестовые платежи, которые останутся в Stripe без возврата: $($preview.testPayments)" -ForegroundColor Yellow }
Write-Host 'Демо-объявления и события вернутся в исходный вид. Данные других аккаунтов не изменятся.'
try {
    $typed = Read-Host 'Чтобы подтвердить, введите имя базы'
} catch {
    Write-Host 'Имя базы нужно ввести вручную. Ничего не изменено.' -ForegroundColor Red
    exit 1
}
if ($typed -cne $preview.database) { Write-Host 'Имя базы не совпало. Ничего не изменено.'; exit 1 }

try {
    $result = (Invoke-Api 'POST' '/admin/demo/reset' $headers (@{ database = $typed } | ConvertTo-Json)).data
} catch {
    $reason = $_.Exception.Message
    if ($_.ErrorDetails -and $_.ErrorDetails.Message) { $reason = $_.ErrorDetails.Message }
    Write-Host "Подготовить демо не удалось: $reason" -ForegroundColor Red
    exit 1
}

$failed = 0
foreach ($scene in $result.scenes) {
    if ($scene.ready) { Write-Host "[готово]    $($scene.id)" -ForegroundColor Green }
    else { $failed++; Write-Host "[не готово] $($scene.id) $($scene.note)" -ForegroundColor Yellow }
}
if ($result.concertDate) { Write-Host "Дата концерта для сцены 7: $($result.concertDate)" }
if ($result.modelQueued) { Write-Host "Модель заново читает (1-2 минуты): $($result.modelQueued -join ', ')" }
foreach ($warning in $result.warnings) { Write-Host "Внимание: $($warning.code) $($warning.detail)" -ForegroundColor Yellow }
if ($failed -gt 0) { exit 2 }
