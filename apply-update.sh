#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie james4android-update.zip e este script para a pasta do repositório e rode: bash apply-update.sh
cd "$(dirname "$0")"
unzip -o james4android-update.zip -x apply-update.sh
rm -rf app/src/main/res/values-pt app/src/main/res/values-ru app/src/main/res/values-zh-rCN
git add -A
git commit -m "AutoEQ pela rede, tiles ViPER/James, presets de EQ, idiomas pt-BR/en" || echo "nada novo para commit"
git push || echo "Se foi rejeitado, rode: git push --force"
