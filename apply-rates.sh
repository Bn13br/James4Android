#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie rates-update.zip e este script para a pasta do repositório e rode: bash apply-rates.sh
cd "$(dirname "$0")"
unzip -o rates-update.zip
git add -A
git commit -m "ViPER: surround de fone, LUFS e DDC funcionam em qualquer taxa de amostragem" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
