#!/bin/bash
# judge.sh PROGRAM FOLDER: a small repository that breaks nothing, then one fault at a time. "+ id" holds, "x id" does not.
set -u
program=$(readlink -f "$1"); work=$(readlink -f "$(mktemp -d "${2:-/tmp}/rules.XXXXXX")"); trap 'rm -rf "$work"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
A=src/core/java/lazuria/core; B=src/mods/one/java/lazuria/mods/one; C=src/multiplayer/java/lazuria/multiplayer
fresh() {
  rm -rf "$work/r"; mkdir -p "$work/r"/{$A,$B,$C,docs/reference,src/test/java,src/playtest/rounds,src/mods/patches/one}; cd "$work/r" || exit 2
  printf 'package lazuria.core;\n\nimport java.util.List;\n\n/** Uses "mod_Words" and lazuria.gone.Nothing in a comment. */\npublic final class Core {\n    public static void run() {\n    }\n}\n' > $A/Core.java
  printf 'package lazuria.mods.one;\n\nimport lazuria.core.Core;\n\nfinal class One {\n    static final String CORE = "lazuria/core/Core$Part";\n\n    void start() {\n        Core.run();\n    }\n}\n' > $B/One.java
  printf 'package lazuria.multiplayer;\n\nfinal class Gate {\n    static int admit(int who) {\n        return who;\n    }\n\n    void listen(Bus bus) {\n        bus.on("net.login", 0, e -> admit(1));\n    }\n}\n' > $C/Gate.java
  printf '# Core\n\n| | |\n| --- | --- |\n| Uses | nothing |\n' | tee src/core/README.md > src/multiplayer/README.md
  printf '# One\n\nSee [core](../../core/README.md) and [a site](https://example.org/x).\n\n| | |\n| --- | --- |\n| Uses | `core` |\n' > src/mods/one/README.md
  printf '# Contract\n\n## Rules\n\n| Rule | Asks | Kept in | Guard |\n| --- | --- | --- | --- |\n| `login.admit` | let in who may | `Gate.admit` | `testAdmits` |\n\n## Else\n\n| `no.rule` | x | `None` | y |\n' > docs/reference/host-contract.md
  printf '# places\nlogin.admit\tfile\t%s\nlogin.admit\tmethod\tadmit\nlogin.admit\tsite\tnet.login\nlogin.admit\tpattern\treturn who;\n' $C/Gate.java > docs/reference/host-places.tsv
  printf 'final class GateTests {\n    public static void testAdmits() {\n        helper("mod_InATest");\n    }\n}\n' > src/test/java/GateTests.java
  printf '[round]\nid = "2026-01-02-city"\ndate = "2026-01-02"\ncommit = "%040d"\ntree = "clean"\npack = "Mixed"\nplan = ""\nlogs = "local/rounds/x"\n\n[verdicts]\nvisit = "93 of 100"\n\n[[defect]]\nrule = "login.admit"\nstate = "open"\n' 0 > src/playtest/rounds/2026-01-02-city.toml
  git init -q . && git add -A && git -c user.name=t -c user.email=t@t commit -q -m start
}
report() { # id, wanted status, status, wanted words, output
  if [ "$2" = "$3" ] && { [ -z "$4" ] || grep -qF -- "$4" <<< "$5"; }; then echo "+ $1"; else echo "x $1: status $3, wanted $2 and \"$4\", got: $5"; fi
}
tree() { local out status=0; out=$("$program" tree . 2>&1) || status=$?; report "tree/$1" "$2" $status "$3" "$out"; }
fault() { fresh; eval "$2"; tree "$1" 1 "$3"; }
pending() { local out status=0; printf '%b' "$2" > "$work/message"; out=$("$program" commit . "$work/message" 2>&1) || status=$?; report "commit/$1" "$3" $status "$4" "$out"; }

fresh; tree clean 0 ""
fault package "sed -i s/lazuria.core/lazuria.cores/ $A/Core.java" "its package is"
fault long "for i in \$(seq 251); do echo 'int x;'; done >> $A/Core.java" "lines of code, more than 250"
fresh; for i in $(seq 300); do echo "import a.B$i;"; echo "// words"; echo; done >> $A/Core.java; tree long-imports 0 ""
fault filler "sed 's/Core/CoreUtils/' $A/Core.java > $A/CoreUtils.java" '"Utils" says nothing'
fault mod-name "sed -i 's/\"lazuria.core.Core.Part\"/\"mod_Thing\"/' $B/One.java" "names the mod mod_Thing"
fault crowded "for i in \$(seq 45); do printf 'package lazuria.core;\nclass C%s {}\n' \$i > $A/C\$i.java; done" "46 files, more than 45"
fault no-card "rm src/core/README.md; sed -i 's/ and .a site.*//; s/See .core.*//' src/mods/one/README.md" "has a card"
fault card-silent "sed -i 's/.core. |/nothing |/' src/mods/one/README.md" 'uses `core`, which its card does not say'
fault card-wrong "sed -i 's/nothing/\`mods\/one\`/' src/core/README.md" 'it uses `mods/one`; no code does'
fault lost-name "sed -i 's/core.Core.Part/core\/Cor/' $B/One.java" "names lazuria.core.Cor"
fault link "echo '[x](gone.md#a)' >> docs/reference/host-contract.md" "links to gone.md"
fault second-method "sed -i 's/void start/static int admit(int a) { return a; }\n    void start/' $B/One.java" "repeats login.admit"
fault second-pattern "sed -i 's/void start/int f(int who) { return  who; }\n    void start/' $B/One.java" "repeats login.admit"
fault second-site "sed -i 's/Core.run();/b.on(\"net.login\", 1, null);/; s/.core. |/nothing |/' $B/One.java src/mods/one/README.md; sed -i /import/d $B/One.java" "listened to in 2 files"
fault stale "sed -i 's/admit/enter/g' $C/Gate.java" "is not in $C/Gate.java any more"
fault moved "git mv $C/Gate.java $C/Door.java" "which is not there"
fault class "sed -i 's/.Gate.admit./\`Door\`/' docs/reference/host-contract.md" "names Door"
fault unplaced "sed -i '/^| .login/p; s/login.admit. | let/login.other\` | let/' docs/reference/host-contract.md" "has no place"
fault no-rule "sed -i 's/^login.admit/login.gone/' docs/reference/host-places.tsv" "login.gone is no rule"
fault caller "printf 'login.admit\tcaller\t%s\n' $A/Core.java >> docs/reference/host-places.tsv; sed -i 's/Core.run/admit(2); Core.run/' $B/One.java" "which only the places of"
fault no-test "sed -i s/testAdmits/testGone/ src/test/java/GateTests.java" "guarded by testAdmits"
fault round-verdict "sed -i /visit/d src/playtest/rounds/*.toml" "no verdict"
fault round-rule "sed -i 's/rule = .*/rule = \"a.b\"/' src/playtest/rounds/*.toml" "a defect names a.b"
fault round-commit "sed -i 's/commit = .*/commit = \"abc\"/' src/playtest/rounds/*.toml" "no 40-digit id"
fresh; mkdir -p local; echo 'package wrong; class Utils {}' > local/Utils.java; echo local/ > .gitignore; tree ignored-files 0 ""
status=0; "$program" tree "$work/none" > /dev/null 2>&1 || status=$?; report tree/no-folder 2 $status "" ""
status=0; "$program" > /dev/null 2>&1 || status=$?; report usage 2 $status "" ""

fresh; echo '// one' >> $B/One.java; git add -A
pending clean 'docs(one): say what One is for\n\nIt was not said.\n' 0 ""
pending type 'stuff: say what One is for\n' 1 'not "type(scope)'
pending long "docs: $(printf 'x%.0s' $(seq 70))\\n" 1 "characters, more than 72"
pending claim 'docs: describe every part\n' 1 'claims "every"'
pending topics 'docs: describe One, move Two\n' 1 "several topics"
pending no-blank 'docs: describe One\nwith no blank line\n' 1 "no blank line"
pending credit 'docs: describe One\n\nCo-Authored-By: someone\n' 1 "credits"
pending empty '# only a comment\n' 1 "empty"
fresh; for i in $(seq 1201); do echo "    int field_number_$i;"; done >> $B/One.java; git add -A; pending big 'feat: add fields to One\n' 1 "more than 1200"
fresh; cp $B/One.java "$work/keep"; for i in $(seq 1300); do echo "    int field_number_$i;"; done > $A/Long.txt; git add -A; git -c user.name=t -c user.email=t@t commit -q -m x; cat $A/Long.txt >> $B/One.java; rm $A/Long.txt; git add -A; pending moved-lines 'refactor: move the fields to One\n' 0 ""
fresh; sed -i 's/return who/return who + 1/' $C/Gate.java; git add -A
pending host-fix 'fix(host): admit the next one\n' 1 "names its rule and its test"
pending host-fix-named 'fix(host): admit the next one\n\nRestores: login.admit\nGuard: test:GateTests.testAdmits\n' 0 ""
pending host-fix-rule 'fix(host): admit the next one\n\nRestores: login.none\nGuard: test:GateTests.testAdmits\n' 1 "is no rule"
pending host-fix-guard 'fix(host): admit the next one\n\nRestores: login.admit\nGuard: test:GateTests.testNothing\n' 1 "names nothing that is staged"
pending host-fix-kind 'fix(host): admit the next one\n\nRestores: login.admit\nGuard: I looked\n' 1 'is not "<kind>:<name>"'
pending host-fix-round 'fix(host): admit the next one\n\nRestores: login.admit\nGuard: live:2026-01-02-city\n' 0 ""
fresh; sed -i /pattern/d docs/reference/host-places.tsv; git add -A
pending place-moved 'refactor: keep fewer places\n' 1 "Architecture-Change"
pending place-explained 'refactor: keep fewer places\n\nArchitecture-Change: the pattern said the same as the method\n' 0 ""
