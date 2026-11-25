# Windows built-in OCR (Windows.Media.Ocr), used when TESSERACT_COMMAND is not configured.
# Usage: powershell -NoProfile -ExecutionPolicy Bypass -File windows-ocr.ps1 <absolute-image-path>
# Output: one JSON document on stdout with the language, image size, and word-level bounding boxes.
#         {"language":"zh-Hans-CN","width":1220,"height":2712,"lines":[{"text":"...","words":[{"text":"...","x":0,"y":0,"w":0,"h":0}]}]}
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

Add-Type -AssemblyName System.Runtime.WindowsRuntime

$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
  $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
})[0]

function Await($WinRtTask, $ResultType) {
  $asTask = $asTaskGeneric.MakeGenericMethod($ResultType)
  $netTask = $asTask.Invoke($null, @($WinRtTask))
  $netTask.Wait(-1) | Out-Null
  $netTask.Result
}

[Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime] | Out-Null
[Windows.Graphics.Imaging.BitmapDecoder, Windows.Graphics.Imaging, ContentType = WindowsRuntime] | Out-Null
[Windows.Media.Ocr.OcrEngine, Windows.Foundation, ContentType = WindowsRuntime] | Out-Null

$path = $args[0]
if ([string]::IsNullOrWhiteSpace($path)) {
  Write-Output 'ERROR: image path is required'
  exit 3
}

$file = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync($path)) ([Windows.Storage.StorageFile])
$stream = Await ($file.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
$decoder = Await ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
$bitmap = Await ($decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])

$engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
if ($null -eq $engine) {
  Write-Output 'NO_OCR_ENGINE'
  exit 2
}

$result = Await ($engine.RecognizeAsync($bitmap)) ([Windows.Media.Ocr.OcrResult])

$lines = @()
foreach ($line in $result.Lines) {
  $words = @()
  foreach ($word in $line.Words) {
    $words += [pscustomobject]@{
      text = $word.Text
      x = [math]::Round($word.BoundingRect.X, 1)
      y = [math]::Round($word.BoundingRect.Y, 1)
      w = [math]::Round($word.BoundingRect.Width, 1)
      h = [math]::Round($word.BoundingRect.Height, 1)
    }
  }
  $lines += [pscustomobject]@{ text = $line.Text; words = $words }
}

$payload = [pscustomobject]@{
  language = $engine.RecognizerLanguage.LanguageTag
  width = $bitmap.PixelWidth
  height = $bitmap.PixelHeight
  lines = $lines
}

[Console]::Out.Write(($payload | ConvertTo-Json -Depth 8 -Compress))
