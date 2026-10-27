#!/usr/bin/env python3
"""Port of TDLib's example/android/AddIntDef.php.

The upstream Android build post-processes the generated TdApi.java to add
@IntDef annotations for the constructor constants of every polymorphic TDLib
class. The original script needs PHP; this port keeps the build dependency list
smaller and does the same transformation.

Note: since TDLib 1.8 the Java generator emits TdApi.java without any imports,
so the required imports are added unconditionally after the package line.

Usage: python add-intdef.py <path to TdApi.java>
"""

import re
import sys

PATH = sys.argv[1]
with open(PATH, encoding="utf-8") as f:
    source = f.read()

if "@IntDef({" in source:
    sys.exit(0)

imports = (
    "import androidx.annotation.IntDef;\n"
    "\n"
    "import java.lang.annotation.Retention;\n"
    "import java.lang.annotation.RetentionPolicy;\n"
    "\n"
)

package_line = re.search(r"^package [A-Za-z0-9_.]+;\s*$", source, re.MULTILINE)
if package_line:
    end = package_line.end()
    source = source[:end] + "\n\n" + imports + source[end:]
else:
    source = imports + source

children = {}
for match in re.finditer(r"public static class ([A-Za-z0-9]+) extends ([A-Za-z0-9]+)", source):
    name, parent = match.group(1), match.group(2)
    if parent == "Object":
        continue
    children.setdefault(parent, []).append("            " + name + ".CONSTRUCTOR")


def annotate(match):
    header = match.group(0)
    name = match.group(1)
    values = ",\n".join(children.get(name, []))
    return (
        header
        + "\n\n        /**\n"
        "         * Describes possible values returned by getConstructor().\n"
        "         */\n"
        "        @Retention(RetentionPolicy.SOURCE)\n"
        "        @IntDef({\n"
        + values
        + "\n        })\n"
        "        public @interface Constructors {}\n\n"
        "        /**\n"
        "         * @return identifier uniquely determining type of the object.\n"
        "         */\n"
        "        @Constructors\n"
        "        @Override\n"
        "        public abstract int getConstructor();"
    )


source = re.sub(
    r"public abstract static class ([A-Za-z0-9]+)(<R extends Object>)? extends Object [{]",
    annotate,
    source,
)

with open(PATH, "w", encoding="utf-8") as f:
    f.write(source)
