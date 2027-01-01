#!/data/data/com.termux/files/usr/bin/bash
# Uso: copie tile-update.zip e este script para a pasta do repositório e rode: bash apply-tile.sh
cd "$(dirname "$0")"
unzip -o tile-update.zip
# nunca versionar a chave de assinatura nem as senhas
for f in keystore.b64 SEGREDOS.txt '*.jks'; do
  grep -qxF "$f" .gitignore 2>/dev/null || echo "$f" >> .gitignore
done
git add -A
git commit -m "Tile liga os motores direto, sem notificacao para tocar" || echo "nada novo para commit"
git pull --rebase -X theirs origin main
git push
