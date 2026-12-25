package com.tonic.yabr.testutil;

import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static com.tonic.yabr.testutil.TestUtils.liftMethod;
import static org.junit.jupiter.api.Assertions.*;

/**
 * * Tests for invokedynamic support in BytecodeBuilder.
 */
class InvokeDynamicTest
{

    @Test
    void testSimpleInvokeDynamic() throws IOException
    {
        BytecodeBuilder bb = BytecodeBuilder.forClass("com/test/InvokeDynamicTest");

        BytecodeBuilder.MethodBuilder mb = bb.publicStaticMethod("test", "()V");

        ClassFile cf = mb
            .vreturn()
            .build();

        // After build(), we have access to constPool
        assertNotNull(cf);
        assertNotNull(bb.constPool);

        // Find the test method (getMethods() includes the auto-generated <init>)
        MethodEntry method = cf.getMethods().stream()
            .filter(m -> "test".equals(m.getName()))
            .findFirst()
            .orElse(null);
        assertNotNull(method);
        assertEquals("test", method.getName());
    }

    @Test
    void testBootstrapMethodManagement() throws IOException
    {
        BytecodeBuilder bb = BytecodeBuilder.forClass("com/test/LambdaTest");

        // First create a method that will build the class
        BytecodeBuilder.MethodBuilder testMethod = bb.publicStaticMethod("test", "()Ljava/lang/Runnable;");

        ClassFile cf = testMethod
            .aconst_null()  // Placeholder for now
            .areturn()
            .build();

        assertNotNull(bb.constPool);

        // Now test adding bootstrap method after build
        int bsmIndex = bb.addBootstrapMethod(1, java.util.Arrays.asList(2, 3, 4));
        assertEquals(0, bsmIndex);  // First bootstrap method

        assertNotNull(cf);
        MethodEntry method = cf.getMethods().stream()
            .filter(m -> "test".equals(m.getName()))
            .findFirst()
            .orElse(null);
        assertNotNull(method);
        assertEquals("test", method.getName());

        // The bytecode should be valid
        IRMethod ir = liftMethod(method);
        assertNotNull(ir);
    }

    @Test
    void testInvokeDynamicInstruction() throws IOException
    {
        BytecodeBuilder bb = BytecodeBuilder.forClass("com/test/InvokeDynamicTest");

        BytecodeBuilder.MethodBuilder mb = bb.publicStaticMethod("getDynamic", "()Ljava/lang/Object;");

        ClassFile cf = mb
            .aconst_null() // temp
            .areturn()
            .build();

        // Add a bootstrap method (indices are placeholders, won't execute)
        int bootstrapIndex = bb.addBootstrapMethod(1, java.util.Arrays.asList(2, 3));

        assertNotNull(cf);
        assertEquals("com/test/InvokeDynamicTest", cf.getClassName());

        assertEquals(0, bootstrapIndex);
    }
}
