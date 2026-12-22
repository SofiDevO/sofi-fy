#!/usr/bin/env bash
# Navegación de la documentación del proyecto (fuente de verdad en Obsidian).
#
# Funciona SIEMPRE sin Obsidian ni su CLI: lee los .md y busca con grep.
# Si detecta Obsidian abierto (`pgrep -x obsidian`) y el CLI `obsidian` está
# disponible, lo usa como atajo opcional para abrir/consultar backlinks/search.
#
# Uso:
#   scripts/docs_nav.sh index
#   scripts/docs_nav.sh open <nota>        # p. ej. 02_ARCHITECTURE o 17_REFACTOR_BACKLOG
#   scripts/docs_nav.sh read <nota>
#   scripts/docs_nav.sh backlinks <nota>
#   scripts/docs_nav.sh search "<texto>"
#   scripts/docs_nav.sh pending            # resumen de estado y tareas pendientes
#   scripts/docs_nav.sh check              # valida enlaces relativos y wikilinks de notas
set -euo pipefail

DOCS_DIR="${SOFI_DOCS_DIR:-/home/sofidev/obsidian-sofi/04_PROJECTS/music-streaming-app}"
VAULT_DIR="$(cd "$DOCS_DIR/../.." && pwd)"
VAULT_REL="$(realpath --relative-to="$VAULT_DIR" "$DOCS_DIR")"

has_obsidian() {
    command -v obsidian >/dev/null 2>&1 && pgrep -x obsidian >/dev/null 2>&1
}

resolve_note() {
    local raw="${1:?falta la nota}"
    local stem="${raw%.md}"
    if [[ ! -f "$DOCS_DIR/$stem.md" ]]; then
        echo "Nota no encontrada: $stem.md (ver $DOCS_DIR/00_INDEX.md)" >&2
        exit 1
    fi
    printf '%s.md' "$stem"
}

usage() {
    cat <<'EOF'
Uso: docs_nav.sh <comando> [args]
  index                 Abre 00_INDEX (Obsidian si está abierto) y lo muestra
  open <nota>           Abre la nota en Obsidian si está abierto; si no, imprime su ruta
  read <nota>           Imprime la nota completa (no requiere Obsidian)
  backlinks <nota>      Backlinks (CLI si está abierto) + grep local de wikilinks/relativos
  search <texto>        Busca en la documentación (CLI si está abierto) + grep local
  pending               Resume estado y enlaces a tareas pendientes
  check                 Valida enlaces relativos y wikilinks de notas del proyecto
EOF
}

cmd="${1:-index}"
shift || true

case "$cmd" in
    index)
        if has_obsidian; then
            obsidian open "path=$VAULT_REL/00_INDEX.md" >/dev/null 2>&1 || true
        fi
        cat "$DOCS_DIR/00_INDEX.md"
        ;;
    open)
        note="$(resolve_note "${1:-}")"
        if has_obsidian && obsidian open "path=$VAULT_REL/$note" >/dev/null 2>&1; then
            echo "Abierto en Obsidian: $note"
        else
            echo "$DOCS_DIR/$note"
        fi
        ;;
    read)
        note="$(resolve_note "${1:-}")"
        cat "$DOCS_DIR/$note"
        ;;
    backlinks)
        note="$(resolve_note "${1:-}")"
        stem="${note%.md}"
        if has_obsidian; then
            obsidian backlinks "path=$VAULT_REL/$note" 2>/dev/null || true
        fi
        # Fallback (y complemento): enlaces locales en wikilink o Markdown relativo.
        grep -RInE "\[\[${stem}(]|\||#)|\]\(\./${note}\)" "$DOCS_DIR" --include='*.md' \
            | grep -v "^$DOCS_DIR/$note:" || true
        ;;
    search)
        query="${*:-}"
        if [[ -z "$query" ]]; then
            echo "Uso: docs_nav.sh search \"<texto>\"" >&2
            exit 2
        fi
        if has_obsidian; then
            obsidian search "query=$query" 2>/dev/null || true
        fi
        grep -RIn --include='*.md' -i -- "$query" "$DOCS_DIR" || true
        ;;
    pending)
        echo "# Estado y tareas pendientes"
        echo
        echo "Documentos clave:"
        echo "  - Estado vigente: $DOCS_DIR/AI_CONTEXT.md"
        echo "  - Backlog/cola futura: $DOCS_DIR/17_REFACTOR_BACKLOG.md"
        echo "  - Endpoints pendientes: $DOCS_DIR/18_RESEARCH_PROVIDER_ENDPOINTS.md (§2.3 y §3.2)"
        echo "  - Roadmap/v2: $DOCS_DIR/04_ROADMAP.md"
        echo "  - QA física: $DOCS_DIR/15_QA_FISICA.md"
        echo
        echo "--- 00_INDEX.md §3 ---"
        python3 - "$DOCS_DIR/00_INDEX.md" <<'PY'
import pathlib, re, sys
text = pathlib.Path(sys.argv[1]).read_text()
m = re.search(r'(?ms)^## 3\..*?(?=^## |\Z)', text)
print(m.group(0).strip() if m else 'No se encontró la sección 3 en 00_INDEX.md')
PY
        echo
        echo "--- Pendientes de proveedores (18_RESEARCH_PROVIDER_ENDPOINTS.md) ---"
        python3 - "$DOCS_DIR/18_RESEARCH_PROVIDER_ENDPOINTS.md" <<'PY'
import pathlib, re, sys
text = pathlib.Path(sys.argv[1]).read_text()
for pat in (r'(?ms)^### 2\.3 .*?(?=^### |^---|\Z)', r'(?ms)^### 3\.2 .*?(?=^### |^---|\Z)'):
    m = re.search(pat, text)
    if m:
        print(m.group(0).strip())
        print()
PY
        ;;
    check)
        python3 - "$DOCS_DIR" "$VAULT_DIR" <<'PY'
import pathlib, re, sys
base = pathlib.Path(sys.argv[1])
vault = pathlib.Path(sys.argv[2])
stems = {p.stem for p in base.glob('*.md')}
# Wikilinks a otras notas del vault (p. ej. [[ui-navegacion-glass]] de otro proyecto)
vault_stems = None

def in_vault(stem):
    global vault_stems
    if vault_stems is None:
        vault_stems = {p.stem for p in vault.rglob('*.md')}
    return stem in vault_stems

errors = 0
for p in sorted(base.glob('*.md')):
    text = p.read_text()
    text = re.sub(r'```.*?```', '', text, flags=re.S)
    text = re.sub(r'`[^`]*`', '', text)
    for m in re.finditer(r'\[\[([^\]|#]+)(?:#[^\]|]+)?(?:\|[^\]]+)?\]\]', text):
        target = m.group(1).strip()
        if target.endswith(('.png', '.jpg', '.jpeg', '.webp', '.gif')):
            continue
        if '.' in target and not target.endswith('.md'):
            continue
        target = target.removesuffix('.md')
        if target not in stems and not in_vault(target):
            print(f'{p.name}: wikilink roto -> [[{m.group(1)}]]')
            errors += 1
    for m in re.finditer(r'\]\(\./([^)#]+?\.md)(?:#[^)]+)?\)', text):
        target = m.group(1)
        if not (base / target).exists():
            print(f'{p.name}: enlace relativo roto -> ./{target}')
            errors += 1
print('OK: enlaces de notas válidos' if not errors else f'{errors} enlace(s) roto(s)')
sys.exit(1 if errors else 0)
PY
        ;;
    -h|--help|help)
        usage
        ;;
    *)
        echo "Comando desconocido: $cmd" >&2
        usage >&2
        exit 2
        ;;
esac
