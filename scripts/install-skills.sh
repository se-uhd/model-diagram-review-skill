#!/bin/sh
# Installs the skills write-statecharts and write-domain-model in a project without a plugin system, such as a course
# repository. The script copies both skills into each skills folder and the catalog of the rules, which the skills
# read, into the folder .model-diagram-review/rules of the project. In each copy, it rewrites the path of the catalog
# relative to the folder of the copy, and it wraps each paragraph with the path again at 120 characters. A second run
# replaces the copies and the catalog.
#
# Before it writes a file, the script refuses a skills folder with `..` or an absolute path, a symbolic link on the way
# from the project root to a skills folder or to the catalog, and a skills folder or catalog that is, lies in, or holds
# the plugin folder of this checkout. A link on the way would let `rm -rf` and the copies reach folders outside the
# project, and the path of the catalog in a copy would not resolve along the real folders. A link at a copy itself is
# safe, because `rm -rf` removes only the link.
#
# Usage: scripts/install-skills.sh <project root> <skills folder>...
#
# Each skills folder is a path relative to the project root, such as .claude/skills for Claude Code or .agents/skills
# for Codex and pi.
set -eu

fail() {
    echo "$0: $*" >&2
    exit 2
}

usage() {
    echo "usage: $0 <project root> <skills folder>..." >&2
    echo "Each skills folder is a path relative to the project root, such as .claude/skills or .agents/skills." >&2
    exit 2
}

[ "$#" -ge 2 ] || usage
# An exported CDPATH would make cd print the folder, and the command substitution would capture it.
plugin=$(CDPATH='' cd -- "$(dirname -- "$0")/../plugins/model-diagram-review" && pwd -P)
[ -d "$1" ] || fail "the project root $1 is not a folder"
project=$(CDPATH='' cd -- "$1" && pwd -P)
shift
catalog=.model-diagram-review/rules

# Prints the path $1 without empty parts and `.` parts, such as .claude/skills for ./.claude//skills/.
normalized() {
    out=
    rest=$1/
    while [ -n "$rest" ]; do
        part=${rest%%/*}
        rest=${rest#*/}
        case $part in
            "" | .) ;;
            *) out=${out:+$out/}$part ;;
        esac
    done
    printf '%s\n' "$out"
}

# Fails when a part of the path $1 below the project root is a symbolic link or exists as a file.
check_way() {
    way=$project
    rest=$1/
    while [ -n "$rest" ]; do
        part=${rest%%/*}
        rest=${rest#*/}
        case $part in
            "" | .) continue ;;
        esac
        way=$way/$part
        [ ! -L "$way" ] || fail "$way is a symbolic link on the way to $1, so the script writes nothing"
        [ ! -e "$way" ] || [ -d "$way" ] || fail "$way is not a folder"
    done
}

# Fails when the folder $1 below the project root is the plugin folder of this checkout, lies in it, or holds it. The
# test -ef compares the folders themselves rather than their paths, so a path that names a folder in another letter
# case on a case-insensitive file system also counts.
check_plugin() {
    relative=$(normalized "$1")
    target=$project${relative:+/$relative}
    ancestor=$target
    while :; do
        [ ! "$ancestor" -ef "$plugin" ] || fail "$1 is or lies in the plugin folder $plugin, so the script writes nothing"
        [ "$ancestor" != / ] || break
        ancestor=$(dirname -- "$ancestor")
    done
    ancestor=$plugin
    while :; do
        [ ! "$ancestor" -ef "$target" ] || fail "$1 holds the plugin folder $plugin, so the script writes nothing"
        [ "$ancestor" != / ] || break
        ancestor=$(dirname -- "$ancestor")
    done
}

for folder in "$@"; do
    case /$folder/ in
        //* | */../*) fail "the skills folder '$folder' is not a relative path without '..'" ;;
    esac
done
check_way "$catalog"
check_plugin "$catalog"
for folder in "$@"; do
    check_way "$folder"
    check_plugin "$folder"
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

# Writes the SKILL.md $1 to $2 with the path of the catalog $3, and with "of the project" instead of "of the plugin
# model-diagram-review" right after the path. A paragraph, a run of lines outside the front matter and a code block
# that are neither blank nor a heading, a list item, a table row, a quote, or a link reference definition, is wrapped
# again at 120 characters when it holds the path. A word that would start a block, such as a lone `-`, never starts a
# line. The copy has LF line ends, also from a checkout with CRLF line ends.
copy_skill() {
    awk -v from='<skill-dir>/../../rules/' -v to="$3" '
        function replaced(text,   out, at, tick) {
            out = ""
            while ((at = index(text, from)) > 0) {
                out = out substr(text, 1, at - 1) to
                text = substr(text, at + length(from))
                tick = index(text, "`")
                if (tick > 0 && substr(text, tick, length(plugin)) == plugin) {
                    out = out substr(text, 1, tick - 1) project
                    text = substr(text, tick + length(plugin))
                }
            }
            return out text
        }
        function flush(   i, text, count, words, line) {
            if (lines == 0) return
            text = paragraph[1]
            for (i = 2; i <= lines; i++) text = text " " paragraph[i]
            if (!index(text, from)) {
                for (i = 1; i <= lines; i++) print paragraph[i]
            } else {
                count = split(replaced(text), words, " ")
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
        }
        BEGIN {
            plugin = "` of the plugin model-diagram-review"
            project = "` of the project"
        }
        { sub(/\r$/, "") }
        NR == 1 && $0 == "---" { front = 1; print; next }
        front { if ($0 == "---") front = 0; print replaced($0); next }
        /^```/ { flush(); fenced = !fenced; print; next }
        fenced || /^[ \t]*$/ || /^[ \t]/ || /^(#|[|]|>|[-*+] |[0-9]+[.)] |\[[^]]+\]:)/ {
            flush()
            print replaced($0)
            next
        }
        { paragraph[++lines] = $0 }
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
