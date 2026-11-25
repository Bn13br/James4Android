#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie rate-update.zip e este script para a pasta do repositório e rode: bash apply-rate.sh
cd "$(dirname "$0")"
unzip -o rate-update.zip
git add -A
git commit -m "Taxa de processamento interno adaptativa (automática/44,1/48/96/192 kHz) e status do mixer/saída" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
