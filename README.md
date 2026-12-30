# Koi

**[Run online →](https://ichinoseloki.github.io/koi/)** &nbsp; · &nbsp; **[Download ZIP ↓](https://github.com/IchinoseLoki/koi/archive/refs/heads/main.zip)**

[![Koi · A tiny programming language written in Java](./koi.svg)](https://ichinoseloki.github.io/koi/)

Koi is a small programming language written in Java. The example program calculates damage for five hits in a game. Run it once, change one number, then watch what happens to the third hit.

## Run it in your browser

1. [Open the Koi playground](https://ichinoseloki.github.io/koi/) and click **Run**. The third number is **28**.
2. Change `let power = 8;` to `let power = 10;` and click **Run** again. The third number changes to **32**.
3. Click **Reset**, then **Run to line** with line 7 selected. Click **Step** three times to see the stack reach `[28]`.

The browser edition implements the Koi compiler and stack machine in JavaScript. It checks for 64-bit integer overflow and runs entirely in this tab. The ZIP includes the original Java implementation and the browser edition.

## Run the Java version on your computer

1. [Download Koi](https://github.com/IchinoseLoki/koi/archive/refs/heads/main.zip) and unzip it. Open the folder that contains both `Koi.java` and `combo.koi`.
2. Open a terminal **in that folder**. On Windows, click the File Explorer address bar, type `cmd` and press Enter. On macOS or Linux, open Terminal, type `cd` followed by a space, drag the folder into the window and press Enter.
3. Run `java -version`. If Java is missing or older than 17, install the [Java 21 JDK](https://adoptium.net/temurin/releases/?version=21) for your system. Reopen the terminal in the same folder.

Now run this one command.

```sh
java Koi.java combo.koi
```

You should see five lines.

```text
10
12
28
16
18
```

Why **28**? The third hit normally deals 14 damage. [Line 7 of the example](./combo.koi#L7) doubles it because every third hit is a critical hit.

## Change the damage

Open `combo.koi` in a text editor. Change `let power = 8;` to `let power = 10;`, save the file and run the same command again. The third hit now deals **32** damage. Set the power back to 8 before trying the debugger below.

<details>
<summary><strong>Watch the third hit happen one step at a time</strong></summary>

```sh
java Koi.java --step combo.koi
```

1. At the prompt, type `b 7` and press Enter. Koi runs until it reaches line 7.
2. Press Enter three more times, one at a time. Watch the stack, the list of values Koi is working with. It changes from `[14]` to `[2, 14]` to `[28]`.
3. Type `c` and press Enter to finish, or `q` to quit.

For the full list of instructions, run `java Koi.java --list combo.koi`. To see each instruction as it runs, use `java Koi.java --trace combo.koi`. The trace goes to standard error, keeping the program's output separate.

</details>

<details>
<summary><strong>Write a program from scratch</strong></summary>

Save this as a plain text file named `sum.koi` next to `Koi.java`.

```text
let n = 5;
let total = 0;
while n > 0 {
    total = total + n;
    n = n - 1;
}
print total;
```

Run `java Koi.java sum.koi`. The loop adds 5 + 4 + 3 + 2 + 1 and prints `15`.

Use `let` to create a variable and `=` to change it. Braces create a local scope. The conditions in `if` and `while` treat zero as false. Comparisons return 0 or 1. Use `//` for comments.

</details>

<details>
<summary><strong>Compiler details and tests</strong></summary>

[Koi.java](./Koi.java) reads the source, turns expressions into instructions and runs them on a stack. Variables get numbered slots. Branches jump to an instruction and loops jump back to their condition.

Koi uses signed 64-bit integers. Division rounds toward zero. Overflow and division by zero stop the program with a line and column. The runner allows up to one million instructions and 128 levels of parser nesting. The language has no strings, functions or file operations.

Run these commands one at a time with the JDK installed. The test suite expects the original `combo.koi`.

```sh
javac Koi.java KoiTest.java
java KoiTest
```

A successful run prints `26 checks passed`.

</details>

**File not found?** Run `dir` on Windows or `ls` on macOS or Linux. If you only see a folder called `koi-main`, run `cd koi-main` first.
