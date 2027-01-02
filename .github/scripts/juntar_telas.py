"""Recorta o telefone (ou o caixa) de cada foto, junta tudo numa imagem e a escreve no registro."""
import base64
import io
import sys
from pathlib import Path

from PIL import Image

pasta = Path(sys.argv[1])
fotos = sorted(pasta.glob("kscash-*.png"), key=lambda p: int(p.stem.split("-")[1]))
if not fotos:
    sys.exit("nenhuma foto foi tirada")

recortes = []
for numero, caminho in enumerate(fotos, 1):
    foto = Image.open(caminho).convert("RGB")
    largura, altura = foto.size
    print(f"{caminho.name}: {largura}x{altura}")
    # O telefone e o caixa ficam no meio da janela; a escala da interface é 2.
    meio_x, meio_y = largura // 2, altura // 2
    # A largura cabe o telefone deitado (o gráfico da bolsa).
    recorte = foto.crop((meio_x - 240, meio_y - 240, meio_x + 240, meio_y + 240))
    recortes.append(recorte)
    if numero == 1:
        aviso = foto.crop((largura - 340, 0, largura, 80))

colunas = 6
linhas = (len(recortes) + colunas - 1) // colunas
junta = Image.new("RGB", (colunas * 486, linhas * 486 + 86), (255, 0, 255))
for i, recorte in enumerate(recortes):
    junta.paste(recorte, (i % colunas * 486, i // colunas * 486))
junta.paste(aviso, (0, linhas * 486))

saida = io.BytesIO()
junta.quantize(colors=64).save(saida, "PNG", optimize=True)
texto = base64.b64encode(saida.getvalue()).decode()
print("INICIO-DAS-TELAS")
for i in range(0, len(texto), 4000):
    print("TELA:" + texto[i:i + 4000])
print("FIM-DAS-TELAS")
