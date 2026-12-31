param([Parameter(Mandatory)][string]$Baseline,[Parameter(Mandatory)][string]$Overlay)
$ErrorActionPreference="Stop"
foreach($clip in @($Baseline,$Overlay)){
 $file=(Resolve-Path -LiteralPath $clip).Path
 Write-Output $file
 $audio=ffprobe -v error -select_streams a:0 -show_entries stream=codec_name,sample_rate,channels,duration -of json $file | ConvertFrom-Json
 if(!$audio.streams){throw "Missing audio stream: $file"}
 $audio.streams | Format-List
 ffmpeg -hide_banner -nostats -i $file -map 0:a:0 -af "silencedetect=noise=-45dB:d=0.5,volumedetect" -f null - 2>&1 | Select-String "silence_|mean_volume|max_volume|Error"
 if($LASTEXITCODE -ne 0){throw "Decode failed: $file"}
}
