#!/usr/bin/env bash
set -euo pipefail
export LC_ALL=C

usage() {
    printf 'Usage: bash scripts/change-package.sh <new-base-package>\n'
    printf 'Example: com.example changes the Java package to com.example.pdfmarkdown and the Maven groupId to com.example.\n'
}

fail() {
    printf 'change-package: %s\n' "$*" >&2
    exit 1
}

validate_package() {
    local package=$1 segment
    local -a segments
    [[ $package =~ ^[a-zA-Z_][a-zA-Z0-9_]*(\.[a-zA-Z_][a-zA-Z0-9_]*)*$ ]] ||
        fail "Invalid base package: $package"

    IFS=. read -r -a segments <<< "$package"
    for segment in "${segments[@]}"; do
        case "$segment" in
            _|abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|else|enum|extends|final|finally|float|for|goto|if|implements|import|instanceof|int|interface|long|native|new|package|private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|try|void|volatile|while|true|false|null)
                fail "Java reserves this package segment: $segment"
                ;;
        esac
        case "${segment,,}" in
            con|prn|aux|nul|com[1-9]|lpt[1-9])
                fail "Windows reserves this directory name: $segment"
                ;;
        esac
    done
}

check_paths() {
    local root=$1 source="$1/$old_path" destination="$1/$new_path" parent
    [[ -d $source ]] || fail "Package directory not found: $source"
    [[ $(realpath -m -- "$source") == "$project_root/$source" &&
       $(realpath -m -- "$destination") == "$project_root/$destination" ]] ||
        fail "Package paths must resolve directly under $project_root/$root"
    if [[ -e $destination && ! $source -ef $destination ]]; then
        fail "Destination already exists: $destination"
    fi
    parent=${destination%/*}
    while [[ $parent != "$root" ]]; do
        [[ ! -e $parent || -d $parent ]] || fail "Destination parent is not a directory: $parent"
        parent=${parent%/*}
    done
}

remove_empty_parents() {
    local parent=$1 root=$2
    while [[ $parent != "$root" ]] && rmdir -- "$parent" 2>/dev/null; do
        parent=${parent%/*}
    done
}

move_package() {
    local root=$1 source="$1/$old_path" destination="$1/$new_path" temporary
    if [[ $destination == "$source/"* || $source -ef $destination ]]; then
        temporary=$(mktemp -d "$root/.rename-package.XXXXXX")
        mv -T -- "$source" "$temporary/package"
        remove_empty_parents "${source%/*}" "$root"
        if ! mkdir -p -- "${destination%/*}" || ! mv -T -- "$temporary/package" "$destination"; then
            fail "Cannot move package to $destination. Source files are in $temporary/package"
        fi
        rmdir -- "$temporary"
    else
        mkdir -p -- "${destination%/*}"
        mv -T -- "$source" "$destination"
        remove_empty_parents "${source%/*}" "$root"
    fi
}

if [[ $# -eq 1 && $1 == --help ]]; then
    usage
    exit 0
fi
if [[ $# -ne 1 ]]; then
    usage >&2
    exit 2
fi

new_group=$1
validate_package "$new_group"
cd -P -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
project_root=$(pwd -P)
old_group=$(sed -nE '/^[[:space:]]*<groupId>/{
    s|^[[:space:]]*<groupId>([^<]+)</groupId>[[:space:]]*$|\1|p
    q
}' pom.xml)
[[ -n $old_group ]] || fail "Could not read the Maven groupId from pom.xml"
validate_package "$old_group"
if [[ $old_group == "$new_group" ]]; then
    printf 'The project already uses %s.pdfmarkdown.\n' "$new_group"
    exit 0
fi

old_path="${old_group//./\/}/pdfmarkdown"
new_path="${new_group//./\/}/pdfmarkdown"
roots=(src/main/java src/test/java)
for root in "${roots[@]}"; do
    check_paths "$root"
done

old_group_regex="${old_group//./\\.}"
package_edit="s|\\<${old_group_regex}\\.pdfmarkdown\\>|$new_group.pdfmarkdown|g"
group_tag="<groupId>$old_group_regex</groupId>"
group_edit="s|$group_tag|<groupId>$new_group</groupId>|"

for root in "${roots[@]}"; do
    move_package "$root"
done
find "${roots[@]}" -type f -name '*.java' -exec sed -i -e "$package_edit" {} +
sed -i -e "$package_edit" -e "0,\\|$group_tag|$group_edit" pom.xml
sed -i -e "$package_edit" -e "$group_edit" README.md README.ru.md

printf 'Changed Java package to %s.pdfmarkdown and Maven groupId to %s.\n' "$new_group" "$new_group"
