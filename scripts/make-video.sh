#!/usr/bin/env bash
# ============================================================
# Leen ERP 宣传视频生成脚本（画面 + 中文配音）
# 输入：docs/video/frames/*.jpg（1920x1080 静帧，由产品截图合成）
#       docs/video/audio/*.mp3（可选，旁白配音；由 scripts/make-voice.sh 生成）
# 输出：docs/video/leen-erp-promo.mp4（1920x1080 / 30fps / H.264 + AAC，含中文配音）
# 依赖：ffmpeg 5+（需包含 zoompan / xfade / adelay / amix 滤镜）
# 用法：bash scripts/make-video.sh
#       无 audio 目录或对应 mp3 时自动退化为静音版
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

FRAMES_DIR="docs/video/frames"
AUDIO_DIR="docs/video/audio"
OUT="docs/video/leen-erp-promo.mp4"
FPS=30
XF=0.5            # 场景转场（叠化）时长
VOICE_LEAD=0.45   # 旁白在场景开始后延迟多少秒进入
VOICE_TAIL=0.80   # 旁白结束后至少保留多少秒再切下一场景

# 场景与基础停留时长（秒）；若该场景有配音且放不下，会自动延长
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

n=${#SCENES[@]}
inputs=()
fc=""
durs=()
starts=()
aud_names=()
aud_files=()

# 场景开始时间（考虑转场重叠）：start_i = Σ(前 i 个场景时长) - i * XF
start="0"
for i in "${!SCENES[@]}"; do
  entry="${SCENES[$i]}"
  name="${entry%%:*}"
  base="${entry##*:}"
  f="$FRAMES_DIR/$name.jpg"
  if [ ! -f "$f" ]; then
    echo "错误：缺少静帧 $f（请先根据 docs/video/storyboard.md 重新生成静帧）"
    exit 1
  fi

  # 1) 若有配音，计算该场景实际时长：取「基础时长」与「旁白 + 前后留白」的较大值
  audio="$AUDIO_DIR/$name.mp3"
  if [ -f "$audio" ]; then
    ad=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$audio")
    dur=$(awk -v b="$base" -v a="$ad" -v lead="$VOICE_LEAD" -v tail="$VOICE_TAIL" \
      'BEGIN { d = b; need = a + lead + tail; if (need > d) d = need; printf "%.2f", d }')
    aud_files+=("$audio")
    aud_names+=("$name")
  else
    dur="$base"
  fi

  inputs+=(-i "$f")
  starts+=("$start")
  durs+=("$dur")

  frames=$(awk -v d="$dur" -v fps="$FPS" 'BEGIN { printf "%d", d * fps }')
  fc+="[$i:v]scale=3840:2160:flags=lanczos,zoompan=z='min(zoom+0.00035,1.06)':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=${frames}:s=1920x1080:fps=${FPS},setsar=1,format=yuv420p[v$i];"

  start=$(awk -v s="$start" -v d="$dur" -v x="$XF" 'BEGIN { printf "%.3f", s + d - x }')
done

# 2) 场景之间用 xfade 叠化，偏移量逐个累加
offset="0"
for ((i = 1; i < n; i++)); do
  prev_dur="${durs[$((i - 1))]}"
  offset=$(awk -v o="$offset" -v d="$prev_dur" -v x="$XF" 'BEGIN { printf "%.3f", o + d - x }')
  if [ "$i" -eq 1 ]; then
    fc+="[v0][v1]xfade=transition=fade:duration=${XF}:offset=${offset}[x1];"
  else
    fc+="[x$((i - 1))][v${i}]xfade=transition=fade:duration=${XF}:offset=${offset}[x$i];"
  fi
done

# 3) 片头淡入、片尾淡出
total=$(awk -v o="$offset" -v d="${durs[$((n - 1))]}" 'BEGIN { printf "%.3f", o + d }')
fade_out=$(awk -v t="$total" 'BEGIN { printf "%.3f", t - 1.0 }')
fc+="[x$((n - 1))]fade=t=in:st=0:d=0.5,fade=t=out:st=${fade_out}:d=1.0,format=yuv420p[vout]"

# 4) 配音轨：每段旁白按「场景开始 + VOICE_LEAD」延迟后叠加
map_audio=()
has_audio=0
if [ "${#aud_files[@]}" -gt 0 ]; then
  has_audio=1
  fc+=";"
  mix=""
  for k in "${!aud_files[@]}"; do
    aname="${aud_names[$k]}"
    si=-1
    for i in "${!SCENES[@]}"; do
      if [ "${SCENES[$i]%%:*}" = "$aname" ]; then si=$i; break; fi
    done
    in_idx=$((n + k))
    inputs+=(-i "${aud_files[$k]}")
    ms=$(awk -v s="${starts[$si]}" -v lead="$VOICE_LEAD" 'BEGIN { printf "%d", (s + lead) * 1000 }')
    out_label="a${k}"
    fc+="[$in_idx:a]aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo,adelay=delays=${ms}:all=1[$out_label];"
    mix+="[$out_label]"
  done
  if [ "${#aud_files[@]}" -eq 1 ]; then
    fc+="${mix}loudnorm=I=-16:TP=-1.5:LRA=11,alimiter=limit=0.97,apad[aout];"
  else
    fc+="${mix}amix=inputs=${#aud_files[@]}:duration=longest:normalize=0,loudnorm=I=-16:TP=-1.5:LRA=11,alimiter=limit=0.97,apad[aout];"
  fi
  fc="${fc%;}"
  map_audio=(-map "[aout]" -c:a aac -b:a 160k -ar 48000)
fi

echo "合成 ${n} 个场景，时长 ${total}s，配音 $([ "$has_audio" -eq 1 ] && echo "${#aud_files[@]} 段" || echo "无") ..."
mkdir -p "$(dirname "$OUT")"
ffmpeg -y -hide_banner -loglevel warning \
  "${inputs[@]}" \
  -filter_complex "$fc" \
  -map "[vout]" "${map_audio[@]}" -shortest \
  -c:v libx264 -preset medium -crf 23 -pix_fmt yuv420p \
  -movflags +faststart -r "$FPS" \
  "$OUT"

echo "完成：$OUT"
ffprobe -v error -show_entries format=duration,size -of default=noprint_wrappers=1 "$OUT"

# 输出场景时间表（便于同步更新 storyboard.md）
echo ""
echo "场景时间表（秒）："
for i in "${!SCENES[@]}"; do
  name="${SCENES[$i]%%:*}"
  printf "  %-24s 开始 %7.2f   时长 %5.2f\n" "$name" "${starts[$i]}" "${durs[$i]}"
done
