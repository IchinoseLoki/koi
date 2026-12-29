import java.nio.file.*;
import java.util.*;

public final class KoiTest {
    private static int checks;
    static void check(boolean pass, String name) {
        if (!pass) throw new AssertionError(name);
        ++checks;
    }
    static Koi.Program compile(String s) { return new Koi.Compiler(s).compile(); }
    static void ok(String s, Long... expected) {
        List<Long> out = new ArrayList<>();
        Koi.run(compile(s), 5000, out::add, null);
        check(out.equals(List.of(expected)), s + " yielded " + out);
    }
    static void error(String s, String part) {
        try { Koi.run(compile(s), 50, x -> {}, null); }
        catch (Koi.Fail e) {
            check(e.getMessage().contains(part), "unexpected error: " + e.getMessage());
            return;
        }
        throw new AssertionError("should have failed: " + s);
    }
    public static void main(String[] args) throws Exception {
        ok("");
        ok("print 2+3*4; print (2+3)*4; print 20/5/2;", 14L,20L,2L);
        ok("print -7/3; print -7%3; print --2;", -2L,-1L,2L);
        ok("print 2<3==1; print 2!=2; print 5>=5; print 1>5;",1L,0L,1L,0L);
        ok("if 0 { print 1/0; } else { print 9; }",9L);
        ok("let n=5; let x=1; while n>0 { x=x*n; n=n-1; } print x;",120L);
        ok("let a=6; if 1 { let a=a+1; print a; } print a;",7L,6L);
        ok("let n=2; while n { let j=2; while j {print n*j; j=j-1;} n=n-1;}",4L,2L,2L,1L);
        ok("// tabs and CRLF\r\n\tprint 4; // end",4L);
        error("let x=2; let x=1;", "duplicate variable");
        error("let x=x;", "undefined variable");
        error("if 1 {let x=4;} print x;", "undefined variable");
        error("let if=3;", "expected a variable name");
        error("print 1 + 2", "expected ';'");
        error("if 1 {", "expected '}'");
        error("// one\r\nprint ?;", "2:7");
        error("print 3/0;", "1:8  division by zero");
        error("print 3%0;", "remainder by zero");
        error("print 9223372036854775808;", "literal too large");
        error("print 9223372036854775807+1;", "overflow");
        error("print (-9223372036854775807-1)/-1;", "overflow");
        error("while 1 {}", "instruction limit");
        error("print " + "(".repeat(140) + "1" + ")".repeat(140) + ";","nesting too deep");
        String sample=Files.readString(Path.of("combo.koi"));
        ok(sample,10L,12L,28L,16L,18L);
        List<String> history=new ArrayList<>();
        Koi.run(compile(sample),5000,x->{},new Koi.Stepper(new Scanner("b 7\n\n\n\nc\n"),history::add));
        check(history.stream().anyMatch(line->line.contains("PRINT") && line.contains("stack=[28]")),
            "debugger paused on critical hit");
        Koi.Program p=compile("let count=0; count=count+1; print count;");
        List<Long> secondRun=new ArrayList<>();
        Koi.run(p,50,secondRun::add,null);
        Koi.run(p,50,secondRun::add,null);
        check(secondRun.equals(List.of(1L,1L)), "independent VM state");
        System.out.println(checks + " checks passed");
    }
}
