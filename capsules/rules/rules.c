#define _POSIX_C_SOURCE 200809L
#include <ctype.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>

enum { CODE_LINES = 250, BUILD_LINES = 320, FOLDER_FILES = 45, GUARD_GAPS = 10, SUBJECT = 72, NEW_LINES = 1200,
       NEW_FILES = 30, SMALL_EDIT = 5, REASON = 20 };
static const char USES[] = "\n| Uses |", CONTRACT[] = "docs/reference/host-contract.md", PLACES[] = "docs/reference/host-places.tsv",
                  ROUNDS[] = "src/playtest/rounds/";
/* A folder kept whole on purpose, with the files it may hold: each is named after the one thing it covers. */
static const struct { const char *folder; int files; } WHOLE[] = {
    {"src/mods/bridge125/game/lazuria/mods/bridge125/api/era", 67}};
/* Classes the build or a transform makes: no source file holds them. */
static const char *const MADE[] = {"lazuria.hooks.b173.", "lazuria.bridge125.ai125.", "lazuria.net.WideIdsPacket"};
static const char *const FILLER[] = {"Extra", "Extras", "More", "Misc", "Other", "Stuff", "Helper", "Helpers", "Util",
                                     "Utils", "Tmp", "Temp"};
static const char *const TYPES[] = {"feat", "fix", "perf", "refactor", "test", "docs", "build", "ci", "chore", "revert"};
static const char *const CLAIMS[] = {"100%", "complete", "completed", "completely", "full", "fully", "entire", "entirely",
                                     "every", "all", "zero", "perfect", "perfectly", "flawless", "bulletproof",
                                     "ultimate", "finally"};
static const char *const HOST_PATHS[] = {"src/multiplayer/", "src/mods/wideids/", "src/launch/java/lazuria/launch/LoginFeatures"};
static const char *const HOST_SCOPES[] = {"host", "guest", "multiplayer", "wideids"};
static const char *const GUARDS[] = {"test", "oracle125", "lockstep", "twin", "accept", "live"};
#define COUNT(a) (sizeof(a) / sizeof *(a))

typedef struct { char **at; size_t n; } List;
typedef struct { char *path, *text, *code, *bare, *part; } File; /* code: no comments; bare: no literal contents either */
static File *files;
static size_t file_count;
static int broken;
static const char *root;

static void die(const char *what) { fprintf(stderr, "rules: %s\n", what); exit(2); }
static void *need(void *p) { if (!p) die("out of memory"); return p; }
static char *copy(const char *s, size_t n) { char *r = need(malloc(n + 1)); memcpy(r, s, n); r[n] = 0; return r; }
static void add(List *l, char *s) { l->at = need(realloc(l->at, (l->n + 1) * sizeof *l->at)); l->at[l->n++] = s; }
static bool has(const List *l, const char *s) {
  for (size_t i = 0; i < l->n; i++) if (!strcmp(l->at[i], s)) return true;
  return false;
}
static bool starts(const char *s, const char *with) { return !strncmp(s, with, strlen(with)); }
static bool ends(const char *s, const char *with) {
  size_t a = strlen(s), b = strlen(with);
  return a >= b && !strcmp(s + a - b, with);
}
static bool any(const char *s, const char *const *of, size_t n) {
  for (size_t i = 0; i < n; i++) if (!strcmp(s, of[i])) return true;
  return false;
}
static bool under(const char *s, const char *const *of, size_t n) {
  for (size_t i = 0; i < n; i++) if (starts(s, of[i])) return true;
  return false;
}
static bool name_char(int c) { return isalnum(c) || c == '_' || c == '$'; }
static const char *base(const char *path) { const char *s = strrchr(path, '/'); return s ? s + 1 : path; }

__attribute__((format(printf, 1, 2))) static void fail(const char *format, ...) {
  va_list a;
  va_start(a, format);
  vprintf(format, a);
  va_end(a);
  putchar('\n');
  broken++;
}

static char *slurp(FILE *f, size_t *size) {
  size_t n = 0, room = 1 << 16;
  char *s = need(malloc(room + 1));
  for (size_t got; (got = fread(s + n, 1, room - n, f)) > 0;)
    if ((n += got) == room) s = need(realloc(s, (room *= 2) + 1));
  s[n] = 0;
  if (size) *size = n;
  return s;
}
static char *read_file(const char *path) {
  char full[4096];
  if (snprintf(full, sizeof full, "%s/%s", root, path) >= (int)sizeof full) die("a path is too long");
  FILE *f = fopen(full, "rb");
  if (!f) return NULL;
  char *s = slurp(f, NULL);
  fclose(f);
  return s;
}
/* What git answers, or NULL when it fails. arguments hold no text from outside but names already checked. */
static char *git(size_t *size, const char *arguments) {
  char command[8192];
  if (strchr(root, '\'')) die("the root's path holds a quote");
  if (snprintf(command, sizeof command, "git -C '%s' %s 2>/dev/null", root, arguments) >= (int)sizeof command) die("a command is too long");
  FILE *f = popen(command, "r");
  if (!f) die("cannot run git");
  char *s = slurp(f, size);
  if (pclose(f) != 0) { free(s); return NULL; }
  return s;
}
static List lines(char *s) {
  List l = {0};
  for (char *e; *s; s = e + 1) {
    e = s + strcspn(s, "\n");
    bool last = !*e;
    *e = 0;
    add(&l, s);
    if (last) break;
  }
  return l;
}

/* Java with its comments blanked, and the contents of literals too unless kept. Lines stay where they are. */
static char *strip(const char *s, bool keep) {
  char *out = copy(s, strlen(s)), *o = out;
  while (*s) {
    if (s[0] == '/' && s[1] == '/') while (*s && *s != '\n') { *o++ = ' '; s++; }
    else if (s[0] == '/' && s[1] == '*') {
      const char *e = strstr(s + 2, "*/");
      e = e ? e + 2 : s + strlen(s);
      for (; s < e; s++) *o++ = *s == '\n' ? '\n' : ' ';
    } else if (*s == '"' || *s == '\'') {
      char quote = *s;
      *o++ = *s++;
      while (*s && *s != quote && *s != '\n') {
        int step = *s == '\\' && s[1] ? 2 : 1;
        for (; step; step--) *o++ = keep ? *s++ : (s++, ' ');
      }
      if (*s == quote) *o++ = *s++;
    } else *o++ = *s++;
  }
  *o = 0;
  return out;
}
static char *compact(const char *s) {
  char *out = copy(s, strlen(s)), *o = out;
  for (; *s; s++) if (*s == '\n' || !isspace((unsigned char)*s)) *o++ = *s;
  *o = 0;
  return out;
}

static void load(void) {
  size_t size;
  char *all = git(&size, "ls-files -z -c -o --exclude-standard");
  if (!all) die("git cannot list the files");
  for (char *p = all; p < all + size; p += strlen(p) + 1) {
    bool java = ends(p, ".java");
    if (!java && !ends(p, ".md") && !ends(p, ".toml") && !ends(p, ".tsv")) continue;
    char *text = read_file(p);
    if (!text) continue; /* removed, not staged yet */
    files = need(realloc(files, (file_count + 1) * sizeof *files));
    files[file_count++] = (File){p, text, java ? strip(text, true) : NULL, java ? strip(text, false) : NULL, NULL};
  }
}
static File *find(const char *path) {
  for (size_t i = 0; i < file_count; i++) if (!strcmp(files[i].path, path)) return &files[i];
  return NULL;
}
static bool product(const File *f) { return f->bare && (starts(f->path, "src/") || starts(f->path, "build/")) && !strstr(f->path, "/test/") && !starts(f->path, "src/test/") && !starts(f->path, "src/playtest/"); }

/* The package a file declares, or "". */
static void package(const File *f, char out[256]) {
  *out = 0;
  const char *p = starts(f->bare, "package ") ? f->bare : strstr(f->bare, "\npackage ");
  if (p) sscanf(p + (*p == '\n'), "package %255[a-zA-Z0-9_.]", out);
}

static void check_java(const File *f) {
  char name[256], folder[4096];
  package(f, name);
  for (char *c = name; *c; c++) if (*c == '.') *c = '/';
  snprintf(folder, sizeof folder, "%.*s", (int)(base(f->path) - f->path > 0 ? base(f->path) - f->path - 1 : 0), f->path);
  size_t n = strlen(name), m = strlen(folder);
  if (n && !(ends(folder, name) && (m == n || folder[m - n - 1] == '/'))) fail("%s: its package is %s", f->path, name);
  int count = 0, most = starts(f->path, "build/") ? BUILD_LINES : CODE_LINES;
  for (const char *p = f->bare; *p; p += *p == '\n') {
    size_t length = strcspn(p, "\n");
    count += strspn(p, " \t\r") < length && !starts(p, "import ") && !starts(p, "package ");
    p += length;
  }
  if (count > most) fail("%s: %d lines of code, more than %d", f->path, count, most);
  const char *b = base(f->path);
  for (const char *w = b; *w && *w != '.';) {
    size_t length = 1;
    while (islower((unsigned char)w[length]) || isdigit((unsigned char)w[length])) length++;
    char word[64];
    snprintf(word, sizeof word, "%.*s", (int)length, w);
    if (any(word, FILLER, COUNT(FILLER))) fail("%s: \"%s\" says nothing about what the class does", f->path, word);
    w += length;
  }
  const char *mod = starts(f->path, "src/mods/patches/") ? NULL : f->code;
  while (mod && (mod = strstr(mod, "\"mod_"))) {
    size_t length = 0;
    while (name_char((unsigned char)mod[1 + length])) length++;
    if (length > 4) { fail("%s: names the mod %.*s; one mod's code goes in src/mods/patches", f->path, (int)length, mod + 1); break; }
    mod++;
  }
}

static void check_folders(void) {
  for (size_t i = 0; i < file_count; i++) {
    if (!product(&files[i])) continue;
    size_t length = (size_t)(base(files[i].path) - files[i].path);
    int count = 0;
    bool first = true;
    for (size_t j = 0; j < file_count; j++)
      if (product(&files[j]) && !strncmp(files[j].path, files[i].path, length) && !strchr(files[j].path + length, '/')) {
        first = first && j >= i;
        count++;
      }
    int most = FOLDER_FILES;
    for (size_t k = 0; k < COUNT(WHOLE); k++)
      if (strlen(WHOLE[k].folder) + 1 == length && starts(files[i].path, WHOLE[k].folder)) most = WHOLE[k].files;
    if (first && count > most) fail("%.*s: %d files, more than %d; divide it by subject", (int)length - 1, files[i].path, count, most);
  }
}

/* The part of src a path is in: the nearest folder above it with a card, a README.md with a "Uses" row. Its length, or 0. */
static size_t part(const char *path) {
  char card[4096];
  size_t best = 0;
  for (const char *s = path; (s = strchr(s, '/')); s++) {
    snprintf(card, sizeof card, "%.*s/README.md", (int)(s - path), path);
    const File *f = s - path > 3 ? find(card) : NULL;
    if (f && strstr(f->text, USES)) best = (size_t)(s - path);
  }
  return best;
}
static char *part_name(const char *path) { size_t n = part(path); return copy(n ? path + 4 : path, n ? n - 4 : 0); }

static void check_cards(void) {
  List packages = {0}, holders = {0};
  for (size_t i = 0; i < file_count; i++) {
    char name[256];
    if (!product(&files[i]) || !starts(files[i].path, "src/")) continue;
    package(&files[i], name);
    if (!*files[i].part) fail("%s: no folder above it has a card (a README.md with a \"Uses\" row)", files[i].path);
    else if (*name) { add(&packages, copy(name, strlen(name))); add(&holders, files[i].part); }
  }
  for (size_t c = 0; c < file_count; c++) {
    if (!starts(files[c].path, "src/") || !ends(files[c].path, "/README.md")) continue;
    char *own = files[c].part, *row = strstr(files[c].text, USES);
    if (!row) continue;
    row++;
    List said = {0}, used = {0};
    for (char *p = row, *end = row + strcspn(row, "\n"); (p = strchr(p, '`')) && p < end;) {
      size_t n = strcspn(p + 1, "`");
      add(&said, copy(p + 1, n));
      p += n + 2;
    }
    for (size_t i = 0; i < file_count; i++) {
      if (!product(&files[i]) || !starts(files[i].path, "src/")) continue;
      for (const char *p = strcmp(files[i].part, own) ? NULL : files[i].bare; p && (p = strstr(p, "lazuria.")); p++) {
        if (p > files[i].bare && (name_char((unsigned char)p[-1]) || p[-1] == '.')) continue;
        size_t n = 0, dot = 0;
        while (name_char((unsigned char)p[n]) || p[n] == '.') { if (p[n] == '.' && isupper((unsigned char)p[n + 1])) { dot = n; break; } n++; }
        for (size_t k = 0; dot && k < packages.n; k++)
          if (strlen(packages.at[k]) == dot && !strncmp(packages.at[k], p, dot) && strcmp(holders.at[k], own) && !has(&used, holders.at[k]))
            add(&used, holders.at[k]);
      }
    }
    for (size_t k = 0; k < used.n; k++) if (!has(&said, used.at[k])) fail("%s: uses `%s`, which its card does not say", files[c].path, used.at[k]);
    for (size_t k = 0; k < said.n; k++) if (!has(&used, said.at[k])) fail("%s: the card says it uses `%s`; no code does", files[c].path, said.at[k]);
  }
}

/* Class names held in text: the compiler cannot see them, and one that names nothing stops the game as it starts. */
static void check_names(void) {
  List classes = {0};
  for (size_t i = 0; i < file_count; i++) {
    char name[256], full[640];
    if (!files[i].bare) continue;
    package(&files[i], name);
    const char *b = base(files[i].path);
    snprintf(full, sizeof full, "%s%s%.*s", name, *name ? "." : "", (int)strcspn(b, "."), b);
    add(&classes, copy(full, strlen(full)));
  }
  for (size_t i = 0; i < file_count; i++) {
    if (!product(&files[i])) continue;
    for (const char *c = files[i].code, *b = files[i].bare; (c = strstr(c, "lazuria")); c++) {
      if (b[c - files[i].code] == 'l' || (c[7] != '.' && c[7] != '/')) continue; /* code, or no path */
      char name[512];
      size_t n = 0;
      bool class = false;
      for (; n < sizeof name - 1 && (name_char((unsigned char)c[n]) || c[n] == '/' || c[n] == '.'); n++) {
        if (class && (c[n] == '/' || c[n] == '.' || c[n] == '$')) break;
        if (n && isupper((unsigned char)c[n]) && (c[n - 1] == '/' || c[n - 1] == '.')) class = true;
        name[n] = c[n] == '/' ? '.' : c[n];
      }
      name[n] = 0;
      if (class && !under(name, MADE, COUNT(MADE)) && !has(&classes, name)) fail("%s: names %s, which is no class here", files[i].path, name);
    }
  }
}

static void check_links(const File *f) {
  for (const char *p = f->text; (p = strstr(p, "](")); p++) {
    char target[1024], full[8192];
    size_t n = strcspn(p + 2, "#) \n");
    snprintf(target, sizeof target, "%.*s", (int)n, p + 2);
    if (!n || strchr(target, ':')) continue;
    snprintf(full, sizeof full, "%s/%.*s%s", root, (int)(base(f->path) - f->path), f->path, target);
    struct stat s;
    if (stat(full, &s)) fail("%s: links to %s, which is not there", f->path, target);
  }
}

/* The rule table of the contract: each row's rule, the class that keeps it and its guard. */
typedef struct { char *rule, *class, *guard; } Row;
static Row *rows;
static size_t row_count;
static void load_contract(const char *text) {
  const char *p = text ? strstr(text, "\n## Rules\n") : NULL;
  if (!p) return;
  List l = lines(copy(p + 10, strlen(p + 10)));
  for (size_t i = 0; i < l.n && !starts(l.at[i], "## "); i++) {
    if (!starts(l.at[i], "| `")) continue;
    /* | `rule` | what it asks | `Class` | guard | */
    char *rule = l.at[i] + 3, *asks = strstr(rule, " | "), *place = asks ? strstr(asks + 3, " | ") : NULL, *guard = place ? strstr(place + 3, " | ") : NULL;
    if (!guard) { fail("%s: a rule's row has no four columns: %.40s", CONTRACT, l.at[i]); continue; }
    rule[strcspn(rule, "`")] = 0;
    *guard = 0;
    char *class = strchr(place, '`');
    class = class ? copy(class + 1, strcspn(class + 1, "`.")) : copy("", 0);
    rows = need(realloc(rows, (row_count + 1) * sizeof *rows));
    rows[row_count++] = (Row){rule, class, guard + 3};
  }
}
static const Row *row_of(const char *rule) {
  for (size_t i = 0; i < row_count; i++) if (!strcmp(rows[i].rule, rule)) return &rows[i];
  return NULL;
}
static bool word_in(const char *s, const char *word) {
  size_t n = strlen(word);
  for (const char *p = s; (p = strstr(p, word)); p++)
    if ((p == s || !isalnum((unsigned char)p[-1])) && !isalnum((unsigned char)p[n])) return true;
  return false;
}

/* A declaration has a type right before the name, and nothing before it that only an expression has. */
static bool declared(const char *line, const char *at) {
  const char *end = at, *w;
  while (end > line && isspace((unsigned char)end[-1])) end--;
  if (end == line || end == at) return false;
  for (const char *c = line; c < end; c++) if (strchr("=(?:", *c)) return false;
  if (!name_char((unsigned char)end[-1]) && end[-1] != '>' && end[-1] != ']') return false;
  for (w = end; w > line && !isspace((unsigned char)w[-1]);) w--;
  static const char *const CALLS[] = {"return", "new", "throw", "else", "case", "assert", "yield", "do"};
  char word[64];
  snprintf(word, sizeof word, "%.*s", (int)(end - w), w);
  return !any(word, CALLS, COUNT(CALLS));
}
/* Whether the file declares (or, when calls, calls) a method of the name. */
static bool uses_method(const File *f, const char *name, bool calls) {
  size_t n = strlen(name);
  for (const char *p = f->bare; (p = strstr(p, name)); p++) {
    if ((p > f->bare && name_char((unsigned char)p[-1])) || p[n + strspn(p + n, " ")] != '(') continue;
    const char *line = p;
    while (line > f->bare && line[-1] != '\n') line--;
    if (declared(line, p) != calls) return true;
  }
  return false;
}

static void check_places(void) {
  File *map = find(PLACES), *contract = find(CONTRACT);
  if (!map && !contract) return;
  if (!map || !contract) { fail("%s and %s go together", PLACES, CONTRACT); return; }
  load_contract(contract->text);
  if (!row_count) fail("%s: no rule table under \"## Rules\"", CONTRACT);
  char **packed = need(calloc(file_count + 1, sizeof *packed));
  for (size_t i = 0; i < file_count; i++) if (product(&files[i])) packed[i] = compact(files[i].code);
  List row = lines(copy(map->text, strlen(map->text))), seen = {0}, told = {0};
  for (size_t i = 0; i < row.n; i++) {
    if (!*row.at[i] || *row.at[i] == '#') continue;
    char *kind = strchr(row.at[i], '\t'), *value = kind ? strchr(kind + 1, '\t') : NULL;
    if (!value) { fail("%s:%zu: not \"rule<tab>kind<tab>value\"", PLACES, i + 1); continue; }
    *kind++ = *value++ = 0;
    static char *rule, *home;
    static List may;
    static bool callers;
    if (!strcmp(kind, "file")) {
      rule = row.at[i]; home = value; may = (List){0}; callers = false;
      add(&may, home);
      add(&seen, rule);
      const Row *r = row_of(rule);
      const char *b = base(home);
      if (!find(home)) fail("%s: %s is kept in %s, which is not there", PLACES, rule, home);
      if (!r) fail("%s: %s is no rule of %s", PLACES, rule, CONTRACT);
      else if (strlen(r->class) != strcspn(b, ".") || !starts(b, r->class)) fail("%s: %s names %s; %s keeps it in %s", CONTRACT, rule, r->class, PLACES, home);
      for (size_t k = i + 1; k < row.n && starts(row.at[k], rule) && row.at[k][strlen(rule)] == '\t'; k++)
        if (starts(strchr(row.at[k], '\t') + 1, "caller\t")) { char *c = strrchr(row.at[k], '\t') + 1; add(&may, c); callers = true; if (!find(c)) fail("%s: %s may be called from %s, which is not there", PLACES, rule, c); }
      continue;
    }
    if (!rule || strcmp(rule, row.at[i])) { fail("%s:%zu: %s has no file row before this one", PLACES, i + 1, row.at[i]); continue; }
    if (!strcmp(kind, "caller")) continue;
    if (!has(&told, rule)) add(&told, rule);
    bool method = !strcmp(kind, "method"), site = !strcmp(kind, "site"), here = false;
    if (!method && !site && strcmp(kind, "pattern")) { fail("%s:%zu: %s is no kind of place", PLACES, i + 1, kind); continue; }
    char wanted[1024];
    snprintf(wanted, sizeof wanted, site ? ".on(\"%s\"" : "%s", value);
    char *sought = compact(wanted);
    int sites = 0;
    for (size_t j = 0; j < file_count; j++) {
      if (!product(&files[j])) continue;
      bool ours = !strcmp(files[j].path, home), found = method ? uses_method(&files[j], value, false) : strstr(packed[j], sought) != NULL;
      sites += found;
      if (found && (ours || (!method && has(&may, files[j].path)))) here = true;
      else if (found && !site) fail("%s: %s repeats %s, whose one place is %s", files[j].path, value, rule, home);
      if (method && callers && !has(&may, files[j].path) && uses_method(&files[j], value, true)) fail("%s: calls %s, which only the places of %s may", files[j].path, value, rule);
    }
    if (site && sites != 1) fail("%s: the hook %s is listened to in %d files, not 1", rule, value, sites);
    if (!site && !here) fail("%s: %s is not in %s any more", rule, value, home);
  }
  int gaps = 0;
  for (size_t i = 0; i < row_count; i++) {
    if (!has(&seen, rows[i].rule)) fail("%s: %s has no place in %s", CONTRACT, rows[i].rule, PLACES);
    gaps += word_in(rows[i].guard, "gap");
    for (const char *p = rows[i].guard; (p = strstr(p, "`test")); p++) {
      char name[256];
      if (sscanf(p + 1, "%255[a-zA-Z0-9_]", name) != 1 || strlen(name) < 6) continue;
      bool found = false;
      for (size_t j = 0; j < file_count && !found; j++) found = files[j].bare && !product(&files[j]) && uses_method(&files[j], name, false);
      if (!found) fail("%s: %s is guarded by %s, which is no test here", CONTRACT, rows[i].rule, name);
    }
  }
  for (size_t i = 0; i < seen.n; i++) if (!has(&told, seen.at[i])) fail("%s: %s has nothing to recognise a second place by", PLACES, seen.at[i]);
  if (gaps > GUARD_GAPS) fail("%s: %d rules have a gap for a guard, more than %d: a new rule comes with its test", CONTRACT, gaps, GUARD_GAPS);
}

/* key = "value" of a round's record; "" when it is not there. */
static char *value_of(const char *text, const char *key) {
  size_t n = strlen(key);
  for (const char *p = text; p; p = strchr(p, '\n') ? strchr(p, '\n') + 1 : NULL)
    if (!strncmp(p, key, n) && p[n + strspn(p + n, " ")] == '=') { const char *q = strchr(p, '"'); return q ? copy(q + 1, strcspn(q + 1, "\"\n")) : copy("", 0); }
  return copy("", 0);
}
static bool hex(const char *s, size_t n) { return strlen(s) == n && strspn(s, "0123456789abcdef") == n; }
static void check_round(const File *f) {
  char id[256];
  snprintf(id, sizeof id, "%.*s", (int)strcspn(base(f->path), "."), base(f->path));
  const char *t = f->text, *date = value_of(t, "date"), *pack = value_of(t, "pack"), *tree = value_of(t, "tree");
  if (strcmp(value_of(t, "id"), id)) fail("%s: its id is not the file's name", f->path);
  if (strlen(date) != 10 || !starts(id, date)) fail("%s: its date is not the one its name starts with", f->path);
  if (!hex(value_of(t, "commit"), 40)) fail("%s: its commit is no 40-digit id", f->path);
  if (strcmp(tree, "clean") && strcmp(tree, "dirty")) fail("%s: its tree is neither clean nor dirty", f->path);
  if (!*pack || strpbrk(pack, "/\\")) fail("%s: its pack is missing or a path", f->path);
  if (*value_of(t, "plan") && !hex(value_of(t, "plan"), 64)) fail("%s: its plan is no fingerprint", f->path);
  if (*value_of(t, "logs") && !starts(value_of(t, "logs"), "local/")) fail("%s: its logs are not under local/", f->path);
  const char *v = strstr(t, "\n[verdicts]\n");
  if (v) for (v += 12; *v == '#' || *v == '\n'; v += *v ? strcspn(v, "\n") + (v[strcspn(v, "\n")] != 0) : 0) {}
  if (!v || !*v || *v == '[') fail("%s: no verdict: say what each tool reported", f->path);
  for (const char *d = t; (d = strstr(d, "\n[[defect]]")); d++) {
    const char *rule = value_of(d + 1, "rule"), *state = value_of(d + 1, "state");
    if (!row_of(rule) && !starts(rule, "twin:")) fail("%s: a defect names %s, no rule of %s", f->path, *rule ? rule : "nothing", CONTRACT);
    if (strcmp(state, "open") && strcmp(state, "closed")) fail("%s: a defect is neither open nor closed", f->path);
  }
}

static void tree(void) {
  load();
  if (!file_count) die("no file to check");
  for (size_t i = 0; i < file_count; i++) files[i].part = part_name(files[i].path);
  for (size_t i = 0; i < file_count; i++) {
    if (product(&files[i])) check_java(&files[i]);
    if (ends(files[i].path, ".md")) check_links(&files[i]);
  }
  check_folders();
  check_cards();
  check_names();
  check_places();
  for (size_t i = 0; i < file_count; i++) if (starts(files[i].path, ROUNDS) && ends(files[i].path, ".toml")) check_round(&files[i]);
}

/* The lines of a trailer, its values. */
static List trailers(const List *message, const char *key) {
  List l = {0};
  for (size_t i = 0; i < message->n; i++)
    if (starts(message->at[i], key)) { char *v = message->at[i] + strlen(key); v += strspn(v, " "); if (*v) add(&l, v); }
  return l;
}

static void check_subject(char *s) {
  size_t characters = 0;
  for (char *c = s; *c; c++) characters += ((unsigned char)*c & 0xC0) != 0x80;
  if (characters > SUBJECT) fail("the subject has %zu characters, more than %d", characters, SUBJECT);
  char *summary = strstr(s, ": "), type[32] = "";
  sscanf(s, "%31[a-z]", type);
  if (!summary || !any(type, TYPES, COUNT(TYPES))) { fail("the subject is not \"type(scope): what changed\""); return; }
  summary += 2;
  if (strpbrk(summary, ",&;+")) fail("the subject lists several topics: one commit each");
  int ands = 0;
  for (char *w = strtok(copy(summary, strlen(summary)), " .:()\"'`"); w; w = strtok(NULL, " .:()\"'`")) {
    for (char *c = w; *c; c++) *c = (char)tolower((unsigned char)*c);
    ands += !strcmp(w, "and");
    if (any(w, CLAIMS, COUNT(CLAIMS))) fail("the subject claims \"%s\": say what changed and let a test claim it", w);
  }
  if (ands > 1) fail("the subject lists several topics: one commit each");
}

static bool safe(const char *s) { return *s && *s != '-' && strspn(s, "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-.") == strlen(s); }
static bool staged(const char *format, const char *a, const char *b) {
  char command[1024];
  snprintf(command, sizeof command, format, a, b);
  char *out = git(NULL, command);
  return out && *out;
}
static void check_guard(char *guard) {
  char kind[32] = "", name[256] = "";
  if (sscanf(guard, "%31[a-z0-9]:%255s", kind, name) != 2 || !any(kind, GUARDS, COUNT(GUARDS))) { fail("\"Guard: %s\" is not \"<kind>:<name>\"", guard); return; }
  if (!strcmp(kind, "lockstep") || !strcmp(kind, "twin") || !strcmp(kind, "accept")) return; /* outside this repository */
  bool found = safe(name);
  if (found && !strcmp(kind, "oracle125")) found = staged("ls-files -- 'src/playtest/resources/oracle125/%s.case%s'", name, "");
  else if (found && !strcmp(kind, "live")) found = staged("ls-files -- 'src/playtest/rounds/%s.toml%s'", name, "");
  else if (found) {
    char *method = strchr(name, '.');
    if (method) *method++ = 0;
    found = method ? staged("grep --cached -l -F -e ' %s(' -- ':(glob)**/%s.java'", method, name) : staged("ls-files -- ':(glob)**/%s.java%s'", name, "");
  }
  if (!found) fail("the guard %s:%s names nothing that is staged", kind, name);
}

static void commit(const char *file) {
  FILE *f = fopen(file, "rb");
  if (!f) die("cannot read the message");
  List all = lines(slurp(f, NULL)), message = {0};
  fclose(f);
  for (size_t i = 0; i < all.n; i++) if (*all.at[i] != '#' && (message.n || *all.at[i])) add(&message, all.at[i]);
  if (!message.n) { fail("the message is empty"); return; }
  check_subject(message.at[0]);
  if (message.n > 1 && *message.at[1]) fail("no blank line between the subject and the body");
  for (size_t i = 0; i < message.n; i++) {
    char low[512];
    snprintf(low, sizeof low, "%s", message.at[i] + strspn(message.at[i], " \t"));
    for (char *c = low; *c; c++) *c = (char)tolower((unsigned char)*c);
    if (starts(low, "co-authored-by:") || strstr(low, "generated with")) fail("the message credits a co-author or a tool");
  }
  if (git(NULL, "rev-parse -q --verify MERGE_HEAD")) return; /* its commits were each checked */
  char *diff = git(NULL, "diff --cached -M -U0 --no-color --no-ext-diff");
  if (!diff) die("git cannot show what is staged");
  List l = lines(diff), gone = {0};
  bool host = false, guarded = false;
  for (size_t i = 0; i < l.n; i++) if (l.at[i][0] == '-' && !starts(l.at[i], "--- ") && strlen(l.at[i]) > 12) add(&gone, l.at[i] + 1);
  int added = 0, edited = 0, here = 0;
  const char *path = "";
  for (size_t i = 0; i <= l.n; i++) {
    if (i == l.n || starts(l.at[i], "diff --git ")) { edited += here >= SMALL_EDIT; added += here; here = 0; }
    if (i == l.n) break;
    if (starts(l.at[i], "+++ b/") || starts(l.at[i], "--- a/")) {
      path = l.at[i] + 6;
      host = host || under(path, HOST_PATHS, COUNT(HOST_PATHS));
      guarded = guarded || starts(path, "capsules/") || starts(path, ".githooks/");
    } else if (l.at[i][0] == '-' && !strcmp(path, PLACES)) guarded = true; /* a place moved */
    else if (l.at[i][0] == '+' && l.at[i][1] && !starts(l.at[i], "+++ ")) here += strlen(l.at[i]) <= 12 || !has(&gone, l.at[i] + 1);
  }
  if (edited > NEW_FILES) fail("it writes in %d files, more than %d: one commit for each topic", edited, NEW_FILES);
  if (added > NEW_LINES) fail("it adds %d new lines, more than %d: one commit for each topic (moved lines are free)", added, NEW_LINES);
  List why = trailers(&message, "Architecture-Change:");
  if (guarded && !(why.n && strlen(why.at[0]) >= REASON)) fail("it changes a rule or its place: add \"Architecture-Change: <why>\"");
  char scope[64] = "";
  sscanf(message.at[0], "%*[a-z](%63[a-z0-9-])", scope);
  if (!starts(message.at[0], "fix") || !(host || any(scope, HOST_SCOPES, COUNT(HOST_SCOPES)))) return;
  List restores = trailers(&message, "Restores:"), guards = trailers(&message, "Guard:");
  if (!restores.n || !guards.n) fail("a multiplayer fix names its rule and its test: \"Restores: <rule>\" and \"Guard: <kind>:<name>\"");
  char show[256];
  snprintf(show, sizeof show, "show ':%s'", CONTRACT);
  load_contract(git(NULL, show));
  for (size_t i = 0; i < restores.n; i++) if (!starts(restores.at[i], "twin:") && !row_of(restores.at[i])) fail("\"Restores: %s\" is no rule of %s", restores.at[i], CONTRACT);
  for (size_t i = 0; i < guards.n; i++) check_guard(guards.at[i]);
}

int main(int argc, char **argv) {
  struct stat s;
  bool whole = argc == 3 && !strcmp(argv[1], "tree"), pending = argc == 4 && !strcmp(argv[1], "commit");
  if (!whole && !pending) { fprintf(stderr, "usage: rules tree ROOT | rules commit ROOT MESSAGE\n"); return 2; }
  root = argv[2];
  if (stat(root, &s) || !S_ISDIR(s.st_mode)) die("the root is no folder");
  if (whole) tree(); else commit(argv[3]);
  if (broken) printf("%d broken\n", broken);
  return broken != 0;
}
