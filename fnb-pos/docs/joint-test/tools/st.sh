#!/bin/zsh
# st.sh 名稱 步驟…  ：做完等 3 秒，印這一步的寫入與關鍵請求（看板的讀不印，只數）
cd __JOINT_DIR__/run; n=$1; shift; m=$(python3 seg.py mark); python3 ui.py "$@" ';' wait 3 >/dev/null || echo UIFAIL
echo "## $n（共 $(( $(python3 seg.py mark) - m )) 條）"; W=${W:-260} python3 seg.py show $m | grep -vE '(table|table-area|station|reservation|catalog|sales-restriction|check|return|batch|task|course)/(list|get)|line/list|commerce|realtime|app/version|payment/events'
