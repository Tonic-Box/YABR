package com.tonic.yabr.demo;

import com.tonic.yabr.analysis.source.ast.ASTUtils;
import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.recovery.MethodRecoverer;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.InputStream;

/**
 * Demo showing AST recovery of DemoClass.test and a walk over its recovered statements.
 */
public class DemoTest
{
    /**
     * Recovers the AST of DemoClass.test and prints every statement with its node type.
     * @param args unused
     * @throws Exception if the class resource cannot be read or recovery fails
     */
    public static void main(String[] args) throws Exception
    {
        ClassPool classPool = ClassPool.getDefault();

        try (InputStream is = DemoTest.class.getResourceAsStream("DemoClass.class"))
        {
            if(is == null)
            {
                return;
            }
            ClassFile classFile = classPool.loadClass(is);
            ConstPool constPool = classFile.getConstPool();

            MethodEntry main = classFile.getMethod("test", "([I)V");

            SSA ssa = new SSA(constPool);
            IRMethod irMethod = ssa.lift(main);
            BlockStmt body = MethodRecoverer.recoverMethod(irMethod, main);

            ASTUtils.forEachStatement(body, stmt -> System.out.println("[" + stmt.getClass().getName() + "] " + stmt));
        }
    }
}
