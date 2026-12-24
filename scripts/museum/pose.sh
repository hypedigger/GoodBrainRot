#!/usr/bin/env bash
# dev only: compiles the pure Kotlin part and writes the poses of .tmp/musee/pv/job.txt
J="$HOME/.jdks/jdk-17.0.19+10/bin/java"; G="$(cygpath -m $HOME)/.gradle/caches/modules-2/files-2.1"; f() { cygpath -m $(ls $HOME/.gradle/caches/modules-2/files-2.1/$1 | head -1); }
CP="$(f org.jetbrains.kotlin/kotlin-compiler-embeddable/2.2.10/*/*.jar);$(f org.jetbrains.kotlin/kotlin-stdlib/2.2.10/*/*.jar);$(f org.jetbrains.kotlin/kotlin-script-runtime/2.2.10/*/*.jar);$(f org.jetbrains.kotlin/kotlin-reflect/1.6.10/*/*.jar);$(f org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm/1.8.0/*/*.jar);$(f org.jetbrains/annotations/13.0/*/*.jar)"
O=.tmp/musee/kt; mkdir -p $O/src $O/out; D=app/src/main/java/com/goodbrainrot/app/ui/museum
{ echo "package com.goodbrainrot.app"; echo "object R { object string {"; grep -oh "R\.string\.\w*" $D/MuseumKinds.kt | sort -u | sed 's/R.string.//' | awk '{print "const val " $1 " = " NR}'; echo "}; object drawable {"; grep -oh "R\.drawable\.\w*" $D/MuseumKinds.kt | sort -u | sed 's/R.drawable.//' | awk '{print "const val " $1 " = " NR}'; echo "} }"; } > $O/src/R.kt
printf 'package com.goodbrainrot.app.ui.museum\ninternal class Guest(val kind: Kind, val life: Life, var x: Float = 0f, var z: Float = 0f, var turn: Float = 0f)\n' > $O/src/Guest.kt
sed -e '/org.junit/d' -e 's/@Test//' -e 's#\.\./\.tmp#.tmp#g' -e 's#"src/main#"app/src/main#' .tmp/musee/MuseumDumpTest.kt > $O/src/Dump.kt; echo 'fun main() { MuseumDumpTest().dump() }' >> $O/src/Dump.kt
S="$(cat $D/MuseumModel.kt $D/MuseumLife.kt $D/MuseumPlaces.kt $D/MuseumKinds.kt $O/src/*.kt | md5sum)"
if [ "$S" != "$(cat $O/sum 2>/dev/null)" ]; then "$J" -Xmx1500m -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -no-reflect -jvm-target 17 -cp "$(f org.jetbrains.kotlin/kotlin-stdlib/2.2.10/*/*.jar)" -d $O/out $D/MuseumModel.kt $D/MuseumLife.kt $D/MuseumPlaces.kt $D/MuseumKinds.kt $O/src/*.kt || exit 1; echo "$S" > $O/sum; fi
"$J" -Xmx600m -cp "$(f org.jetbrains.kotlin/kotlin-stdlib/2.2.10/*/*.jar);$(cygpath -m $PWD)/$O/out" com.goodbrainrot.app.ui.museum.DumpKt
