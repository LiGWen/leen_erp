#!/usr/bin/env bash
# ============================================================
# Leen ERP 宣传视频配音生成脚本（edge-tts，微软神经网络语音）
# 输入：下方 NARRATION 数组（场景名|旁白文案）
# 输出：docs/video/audio/<场景名>.mp3
#
# 依赖：pip install edge-tts（需要联网）
# 用法：
#   bash scripts/make-voice.sh
#   VOICE=zh-CN-XiaoxiaoNeural RATE=+10% bash scripts/make-voice.sh   # 更换音色 / 语速
# 可用中文音色：zh-CN-YunxiNeural（云希·男·自然）、zh-CN-YunyangNeural（云扬·男·沉稳）、
#               zh-CN-XiaoxiaoNeural（晓晓·女·亲和）、zh-CN-XiaoyiNeural（晓伊·女·活泼）
# 生成后执行 bash scripts/make-video.sh 重新合成带配音的视频
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VOICE="${VOICE:-zh-CN-YunxiNeural}"
RATE="${RATE:-+10%}"
PITCH="${PITCH:-+0Hz}"
AUDIO_DIR="docs/video/audio"

python -c "import edge_tts" >/dev/null 2>&1 || { echo "错误：未安装 edge-tts，请先执行 pip install edge-tts"; exit 1; }

mkdir -p "$AUDIO_DIR"

# 场景名|旁白文案（与 docs/video/storyboard.md 第 2 节一一对应）
NARRATION=(
  "01-title|Leen ERP，一套精巧、现代、AI 原生的全业务 ERP 脚手架。"
  "02-login|七类角色，一键进入，真实的权限矩阵，开箱即验。"
  "03-dashboard|经营驾驶舱，营收、毛利、库存与应收，一眼看清。"
  "04-ai-assistant|AI 助手，流式对话，问数即得洞察。"
  "05-ai-forecast|智能预测与补货，线性回归加百分之八十置信区间，补货精确到每一个 SKU。"
  "06-ai-drafts|AI 文书，催款函、客户跟进、采购催货，一键生成。"
  "07-sales-orders|销售订单全闭环：确认预占、发货结转，自动生成应收与凭证。"
  "08-sales-detail|每张单据，都有迹可循。"
  "09-purchase-orders|采购入库，价税自动分离，自动生成应付与凭证。"
  "10-inventory|库存余额与移动加权成本，低库存、缺货、超储，自动预警。"
  "11-inventory-movements|库存流水，九类业务，每一笔变动都可追溯。"
  "12-work-orders|生产工单，下达即校验齐套，支持分批完工。"
  "13-receivables|应收账龄与回款，部分收款自动核销。"
  "14-ledger|业财一体，自动过账，借贷必平。"
  "15-mobile|移动端全面适配，小屏同样从容。"
  "16-outro|一条命令启动，五分钟跑通全业务闭环。现在，开始你的智能经营。合作与定制，请联系屏幕下方的邮箱。"
)

echo "音色：$VOICE  语速：$RATE  音调：$PITCH"
for entry in "${NARRATION[@]}"; do
  name="${entry%%|*}"
  text="${entry#*|}"
  out="$AUDIO_DIR/$name.mp3"
  python -m edge_tts --voice "$VOICE" --rate="$RATE" --pitch="$PITCH" --text "$text" --write-media "$out" >/dev/null 2>&1
  dur=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$out")
  printf "  %-24s %6.2fs  %s\n" "$name" "$dur" "$text"
done

echo ""
echo "配音已生成到 $AUDIO_DIR/，接着执行：bash scripts/make-video.sh"
