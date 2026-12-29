![Koi · A tiny programming language written in Java](./koi.svg)

Koi is a small programming language with its own compiler, stack machine and step debugger. Run a five-hit combo, pause on the critical hit and see exactly how the computer gets from `damage * 2` to `28`.

## Try it

Install a JDK 17 or newer, download this repository and open a terminal in its folder. No build tool or additional packages are required.

```sh
java Koi.java combo.koi
java Koi.java --list combo.koi
java Koi.java --step combo.koi
```

The first command prints **10, 12, 28, 16, 18** on separate lines. The second lists the compiled instructions. In the debugger, type `b 7` and press Enter to run to line 7. Press Enter three more times to see the product on the stack.

| Instruction | Stack before execution | Effect |
| --- | --- | --- |
| `GET damage@2` | `[]` | Read damage from local slot 2 |
| `CONST 2` | `[14]` | Push the multiplier |
| `MUL` | `[2, 14]` | Replace both values with their product |
| `PRINT` | `[28]` | Pop and print the result |

Type `c` to continue or `q` to quit. Use `--trace` instead of `--step` to write a full trace to standard error. Standard output contains only the program's results.

## Write a program

Save this as `sum.koi`, then run `java Koi.java sum.koi`. It prints 15.

```text
let n = 5;
let total = 0;
while n > 0 {
    total = total + n;
    n = n - 1;
}
print total;
```

- Declare variables with `let` and update them with `=`. Braces introduce a scope. A declaration can shadow a name from an outer scope.
- Use `if`, `else` and `while` with braced bodies. Zero is false and every other integer is true.
- Arithmetic uses signed 64-bit integers. Division truncates toward zero. Overflow and division by zero stop execution with a line and column.
- Comparisons `== != < <= > >=` produce 0 or 1. Use parentheses to group expressions and `//` for comments.

## How it works

The lexer records each token's position. A precedence-climbing parser emits instructions as it reads expressions. The compiler resolves variables to numbered slots, fills in forward jumps when a block ends and emits a backward jump for each loop. The virtual machine executes these instructions with an operand stack and independent local storage for each run.

Koi has no functions, strings or file operations in the language. The command line runner stops at one million instructions and limits parser nesting to 128 levels. These limits help catch accidental infinite loops. Only run source files you trust.

## Verify

```sh
javac Koi.java KoiTest.java
java KoiTest
```

The tests cover arithmetic, branch targets, scopes, diagnostic locations, instruction limits, isolated runs and a scripted debugger session.
