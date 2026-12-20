#!/usr/bin/env bash
# ============================================================
# Leen ERP 宣传视频生成脚本
# 输入：docs/video/frames/*.jpg（1920x1080 静帧，由产品截图合成）
# 输出：docs/video/leen-erp-promo.mp4（1920x1080 / 30fps / H.264，约 72 秒，无音轨）
# 依赖：ffmpeg 5+（需包含 zoompan / xfade 滤镜）
# 用法：bash scripts/make-video.sh
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

FRAMES_DIR="docs/video/frames"
OUT="docs/video/leen-erp-promo.mp4"
FPS=30
XF=0.5

# 场景与停留时长（秒）：16 个场景，转场 0.5s，总时长约 72s
SCENES=(
  "01-title:4.6"
  "02-login:4.4"
  "03-dashboard:5.4"
  "04-ai-assistant:5.4"
  "05-ai-forecast:5.4"
  "06-ai-drafts:5.0"
  "07-sales-orders:5.0"
  "08-sales-detail:4.4"
  "09-purchase-orders:4.6"
  "10-inventory:5.0"
  "11-inventory-movements:4.6"
  "12-work-orders:4.8"
  "13-receivables:4.8"
  "14-ledger:4.8"
  "15-mobile:5.0"
  "16-outro:6.0"
)

command -v ffmpeg >/dev/null 2>&1 || { echo "错误：未找到 ffmpeg，请先安装并加入 PATH"; exit 1; }

inputs=()
fc=""
n=${#SCENES[@]}

# 1) 每个场景：静帧 4K 放大后做缓慢推近（Ken Burns），输出 1920x1080@30fps
for i in "${!SCENES[@]}"; do
  entry="${SCENES[$i]}"
  name="${entry%%:*}"
  dur="${entry##*:}"
  f="$FRAMES_DIR/$name.jpg"
  if [ ! -f "$f" ]; then
    echo "错误：缺少静帧 $f（请先根据 docs/video/storyboard.md 重新生成静帧）"
    exit 1
  fi
  inputs+=(-i "$f")
  frames=$(awk -v d="$dur" -v fps="$FPS" 'BEGIN { printf "%d", d * fps }')
  fc+="[$i:v]scale=3840:2160:flags=lanczos,zoompan=z='min(zoom+0.00035,1.06)':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=${frames}:s=1920x1080:fps=${FPS},setsar=1,format=yuv420p[v$i];"
done

# 2) 场景之间用 xfade 叠化，偏移量逐个累加
offset="0"
for ((i = 1; i < n; i++)); do
  prev_dur="${SCENES[$((i - 1))]##*:}"
  offset=$(awk -v o="$offset" -v d="$prev_dur" -v x="$XF" 'BEGIN { printf "%.3f", o + d - x }')
  if [ "$i" -eq 1 ]; then
    fc+="[v0][v1]xfade=transition=fade:duration=${XF}:offset=${offset}[x1];"
  else
    fc+="[x$((i - 1))][v${i}]xfade=transition=fade:duration=${XF}:offset=${offset}[x$i];"
  fi
done

# 3) 片头淡入、片尾淡出
total=$(awk -v o="$offset" -v d="${SCENES[$((n - 1))]##*:}" 'BEGIN { printf "%.3f", o + d }')
fade_out=$(awk -v t="$total" 'BEGIN { printf "%.3f", t - 1.0 }')
fc+="[x$((n - 1))]fade=t=in:st=0:d=0.5,fade=t=out:st=${fade_out}:d=1.0,format=yuv420p[vout]"

echo "合成 ${n} 个场景，预计时长 ${total}s ..."
mkdir -p "$(dirname "$OUT")"
ffmpeg -y -hide_banner -loglevel warning \
  "${inputs[@]}" \
  -filter_complex "$fc" \
  -map "[vout]" -an \
  -c:v libx264 -preset medium -crf 23 -pix_fmt yuv420p \
  -movflags +faststart -r "$FPS" \
  "$OUT"

echo "完成：$OUT"
ffprobe -v error -show_entries format=duration,size -of default=noprint_wrappers=1 "$OUT"
