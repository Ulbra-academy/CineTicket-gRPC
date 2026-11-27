"""Gera as páginas HTML dos diagramas a partir dos arquivos Markdown de docs/.

    docs/diagramas.md            -> docs/diagramas.html
    docs/diagramas-explicados.md -> docs/diagramas-explicados.html

Uso (na pasta do projeto): python scripts/gerar_diagramas_html.py
Os blocos ```mermaid viram diagramas; o texto entre eles vira HTML simples
(parágrafos, listas com "- ", **negrito**, *itálico* e `código`).
"""
import html
import re
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
ARQUIVOS = ["diagramas", "diagramas-explicados"]


def inline(texto):
    texto = html.escape(texto)
    texto = re.sub(r"`([^`]+)`", r"<code>\1</code>", texto)
    texto = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", texto)
    texto = re.sub(r"\*(.+?)\*", r"<em>\1</em>", texto)
    return texto


def texto_para_html(bloco):
    """Converte parágrafos e listas (com um nível de recuo) em HTML."""
    saida = []
    nivel = 0  # quantas listas <ul> estão abertas
    for linha in bloco.splitlines():
        item = re.match(r"^( *)- (.*)", linha)
        if item:
            novo_nivel = len(item.group(1)) // 2 + 1
            while nivel < novo_nivel:
                saida.append("<ul>")
                nivel += 1
            while nivel > novo_nivel:
                saida.append("</ul>")
                nivel -= 1
            saida.append(f"<li>{inline(item.group(2))}</li>")
            continue
        while nivel > 0:
            saida.append("</ul>")
            nivel -= 1
        if linha.strip():
            saida.append(f"<p>{inline(linha)}</p>")
    while nivel > 0:
        saida.append("</ul>")
        nivel -= 1
    return "\n".join(saida)


def gerar(nome):
    origem = RAIZ / "docs" / f"{nome}.md"
    if not origem.exists():
        return
    texto = origem.read_text(encoding="utf-8")
    titulo = re.search(r"^# (.*)", texto, re.M).group(1)
    introducao = texto_para_html(texto.split("\n## ")[0].split("\n", 1)[1])

    secoes = ""
    for bloco in texto.split("\n## ")[1:]:
        cabecalho, corpo = bloco.split("\n", 1)
        partes = re.split(r"```mermaid\n(.*?)```", corpo, flags=re.S)
        conteudo = ""
        for i, parte in enumerate(partes):
            if i % 2 == 1:
                conteudo += f'<pre class="mermaid">{html.escape(parte)}</pre>\n'
            else:
                conteudo += texto_para_html(parte)
        secoes += f"<section><h2>{inline(cabecalho)}</h2>\n{conteudo}</section>\n"

    pagina = f"""<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(titulo)}</title>
<style>
body{{margin:0;padding:24px 16px;background:#fff;color:#1f2328;font-family:Segoe UI,system-ui,sans-serif;line-height:1.5}}
main{{max-width:1100px;margin:0 auto}} h1{{font-size:1.6rem}} h2{{font-size:1.2rem;margin:0 0 12px}}
section{{background:#f6f8fa;border:1px solid #d0d7de;border-radius:10px;padding:16px 20px;margin:0 0 24px;overflow-x:auto}}
pre.mermaid{{background:#fff;border-radius:6px;padding:8px;margin:0 0 12px;text-align:center}}
code{{background:#eaeef2;padding:1px 5px;border-radius:4px;font-size:.9em}}
@media print{{section{{page-break-inside:avoid}}}}
</style></head><body><main>
<h1>{html.escape(titulo)}</h1>
{introducao}
<p><em>Precisa de internet para carregar o Mermaid. Para salvar em PDF: Ctrl+P.</em></p>
{secoes}</main>
<script type="module">
import mermaid from "https://cdn.jsdelivr.net/npm/mermaid@11.4.1/dist/mermaid.esm.min.mjs";
mermaid.initialize({{startOnLoad: true, theme: "default"}});
</script></body></html>"""
    destino = RAIZ / "docs" / f"{nome}.html"
    destino.write_text(pagina, encoding="utf-8")
    print(f"docs/{nome}.html gerado")


for arquivo in ARQUIVOS:
    gerar(arquivo)
