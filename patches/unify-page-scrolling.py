from pathlib import Path
import re

p = Path("project/app/src/main/java/com/example/checkdorm/MainActivity.kt")
s = p.read_text()

# Imports required by the unified scrolling and saveable tab-state containers.
required_imports = [
    "import androidx.compose.foundation.rememberScrollState",
    "import androidx.compose.foundation.verticalScroll",
    "import androidx.compose.runtime.saveable.rememberSaveableStateHolder",
]
package_end = s.find("\\n", s.find("package "))
if package_end < 0:
    raise ValueError("Kotlin package declaration not found")
for import_line in required_imports:
    if import_line not in s:
        s = s[:package_end + 1] + import_line + "\\n" + s[package_end + 1:]
        package_end += len(import_line) + 1

def match_pair(text, start, opening, closing):
    depth = 0
    in_string = False
    escaped = False
    line_comment = False
    block_comment = 0
    i = start
    while i < len(text):
        c = text[i]
        n = text[i + 1] if i + 1 < len(text) else ""
        if line_comment:
            if c == "\n": line_comment = False
            i += 1
            continue
        if block_comment:
            if c == "/" and n == "*": block_comment += 1; i += 2; continue
            if c == "*" and n == "/": block_comment -= 1; i += 2; continue
            i += 1
            continue
        if in_string:
            if escaped: escaped = False
            elif c == "\\": escaped = True
            elif c == '"': in_string = False
            i += 1
            continue
        if c == "/" and n == "/": line_comment = True; i += 2; continue
        if c == "/" and n == "*": block_comment = 1; i += 2; continue
        if c == '"': in_string = True; i += 1; continue
        if c == opening: depth += 1
        elif c == closing:
            depth -= 1
            if depth == 0: return i
        i += 1
    raise ValueError(f"Unmatched {opening} at {start}")

# The Members screen already owns a root LazyColumn. Convert only nested lists
# in the other screens so each screen has one continuous vertical scroll surface.
search = 0
converted = 0
while True:
    pos = s.find("LazyColumn(", search)
    if pos < 0: break
    paren = pos + len("LazyColumn")
    paren_end = match_pair(s, paren, "(", ")")
    args = s[paren + 1:paren_end]
    brace = s.find("{", paren_end)
    if brace < 0: raise ValueError("LazyColumn content lambda missing")
    end = match_pair(s, brace, "{", "}")
    block = s[brace + 1:end]
    m = re.search(r"items\(\s*([^,\n]+?)\s*,\s*key\s*=\s*\{[^}]*\}\s*\)\s*\{\s*(\w+)\s*->", block, re.S)
    if not m or "modifier = modifier.fillMaxSize()" in args:
        search = end + 1
        continue
    collection = m.group(1).strip()
    item = m.group(2)
    lambda_open = brace + 1 + block.rfind("{", 0, m.start(2))
    body_start = brace + 1 + m.end()
    body_end = match_pair(s, lambda_open, "{", "}")
    body = s[body_start:body_end]
    replacement = (
        "Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {\n"
        f"            {collection}.forEach {{ {item} ->{body}\n"
        "            }\n        }"
    )
    s = s[:pos] + replacement + s[end + 1:]
    search = pos + len(replacement)
    converted += 1

old = """private fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}"""
new = """private fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}"""
if old not in s: raise ValueError("ScreenColumn definition did not match expected source")
s = s.replace(old, new, 1)

if "    val tabStateHolder = rememberSaveableStateHolder()" not in s:
    s = s.replace("    Scaffold(\n        containerColor", "    val tabStateHolder = rememberSaveableStateHolder()\n\n    Scaffold(\n        containerColor", 1)

old_when = "        when (tab) {\n            0 -> HomeScreen("
new_when = "        tabStateHolder.SaveableStateProvider(key = tab) {\n        when (tab) {\n            0 -> HomeScreen("
if old_when not in s: raise ValueError("Tab switch opening not found")
s = s.replace(old_when, new_when, 1)

close = """            )
        }
    }
    if (confirmRestore) {"""
close_new = """            )
        }
        }
    }
    if (confirmRestore) {"""
if close not in s: raise ValueError("Tab switch closing not found")
s = s.replace(close, close_new, 1)

p.write_text(s)
print(f"Converted {converted} nested lists to page-flow columns.")
print("Remaining LazyColumn instances:", s.count("LazyColumn("))
assert converted >= 3, f"Expected at least three nested lists converted, got {converted}"
assert s.count("LazyColumn(") <= 2, "Only full-page Home/Members LazyColumns should remain"
assert ".verticalScroll(rememberScrollState())" in s
assert "SaveableStateProvider(key = tab)" in s
