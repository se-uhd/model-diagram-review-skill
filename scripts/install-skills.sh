#!/bin/sh
# Installs the skills write-statecharts and write-domain-model in a project without a plugin system, such as a course
# repository. The script copies both skills into each skills folder and the catalog of the rules, which the skills
# read, into the folder .model-diagram-review/rules of the project. In each copy, it rewrites the path of the catalog
# relative to the folder of the copy, and it wraps a paragraph again when the longer path makes one of its lines longer
# than 120 characters. A second run replaces the copies and the catalog.
#
# Usage: scripts/install-skills.sh <project root> <skills folder>...
#
# Each skills folder is a path relative to the project root, such as .claude/skills for Claude Code or .agents/skills
# for Codex and pi.
set -eu

usage() {
    echo "usage: $0 <project root> <skills folder>..." >&2
    echo "Each skills folder is a path relative to the project root, such as .claude/skills or .agents/skills." >&2
    exit 2
}

[ "$#" -ge 2 ] || usage
plugin=$(cd "$(dirname "$0")/../plugins/model-diagram-review" && pwd)
[ -d "$1" ] || { echo "$0: the project root $1 is not a folder" >&2; exit 2; }
project=$(cd "$1" && pwd)
shift
catalog=.model-diagram-review/rules

# A skills folder must stay below the project root, so that the relative path of the catalog in a copy resolves.
for folder in "$@"; do
    case /$folder/ in
        //* | */../*)
            echo "$0: the skills folder '$folder' is not a relative path without '..'" >&2
            exit 2
            ;;
    esac
done

# Prints the path from a skill in the skills folder $1 to the project root, such as ../../.. for .claude/skills.
to_root() {
    path=..
    rest=$1/
    while [ -n "$rest" ]; do
        part=${rest%%/*}
        rest=${rest#*/}
        case $part in
            "" | .) ;;
            *) path=$path/.. ;;
        esac
    done
    printf '%s\n' "$path"
}

# Writes the SKILL.md $1 to $2 with the path of the catalog $3. A paragraph, a run of lines outside the front matter
# and a code block that are neither blank nor a heading, a list item, a table row, a quote, or a link reference
# definition, is wrapped again at 120 characters when a line of it grows longer. A word that would start a block, such
# as a lone `-`, never starts a line.
copy_skill() {
    awk -v from='<skill-dir>/../../rules/' -v to="$3" '
        function replaced(line,   out, at) {
            out = ""
            while ((at = index(line, from)) > 0) {
                out = out substr(line, 1, at - 1) to
                line = substr(line, at + length(from))
            }
            return out line
        }
        function flush(   i, text, count, words, line) {
            if (lines == 0) return
            if (!long) {
                for (i = 1; i <= lines; i++) print paragraph[i]
            } else {
                text = paragraph[1]
                for (i = 2; i <= lines; i++) text = text " " paragraph[i]
                count = split(text, words, " ")
                line = words[1]
                for (i = 2; i <= count; i++) {
                    if (length(line) + 1 + length(words[i]) > 120 && words[i] !~ /^([-*+]|#+|[0-9]+[.)]|>.*)$/) {
                        print line
                        line = words[i]
                    } else {
                        line = line " " words[i]
                    }
                }
                print line
            }
            lines = 0
            long = 0
        }
        NR == 1 && $0 == "---" { front = 1; print; next }
        front { if ($0 == "---") front = 0; print replaced($0); next }
        /^```/ { flush(); fenced = !fenced; print; next }
        fenced || /^[ \t]*$/ || /^[ \t]/ || /^(#|[|]|>|[-*+] |[0-9]+[.)] |\[[^]]+\]:)/ {
            flush()
            print replaced($0)
            next
        }
        {
            line = replaced($0)
            paragraph[++lines] = line
            if (length(line) > 120) long = 1
        }
        END { flush() }
    ' "$1" >"$2"
}

rm -rf "${project:?}/$catalog"
mkdir -p "$project/$catalog"
cp "$plugin"/rules/*.toml "$project/$catalog/"

for folder in "$@"; do
    up=$(to_root "$folder")
    for skill in "$plugin"/skills/*/; do
        name=$(basename "$skill")
        target=$project/$folder/$name
        rm -rf "$target"
        mkdir -p "$target"
        cp -R "$skill". "$target/"
        copy_skill "${skill}SKILL.md" "$target/SKILL.md" "<skill-dir>/$up/$catalog/"
        echo "Installed $folder/$name"
    done
done
echo "Installed the catalog in $catalog"
