package com.tonic.yabr.demo;

import com.tonic.yabr.analysis.Bytecode;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.AccessBuilder;
import com.tonic.yabr.util.Logger;
import com.tonic.yabr.util.ReturnType;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

/**
 * Demo showing modification of an existing class: rename, new field, and a hand-assembled getter.
 */
public class TestModifyClass
{
    /**
     * Loads TestCase.class, renames it, adds a field and a bytecode-built getter, and prints the result.
     * @param args unused
     * @throws IOException if the class resource cannot be read
     */
    public static void main(String[] args) throws IOException
    {
        Logger.setLog(false);
        ClassPool classPool = ClassPool.getDefault();
        try (InputStream is = TestClassCreation.class.getResourceAsStream("TestCase.class"))
        {
            if (is == null)
            {
                throw new IOException("Resource 'TestCase.class' not found.");
            }

            ClassFile classFile = classPool.loadClass(is);
            classFile.setClassName("com.tonic.yabr.TestCaseModified");

            int access = new AccessBuilder().setPublic().setStatic().build();

            classFile.createNewField(access, "testIntField", "I", new ArrayList<>());
            MethodEntry method = classFile.createNewMethod(access, "demoGetter", int.class);
            Bytecode bytecode = new Bytecode(method);
            ConstPool constPool = bytecode.getConstPool();
            int fieldRefIndex = constPool.getIndexOf(constPool.findOrAddField("com/tonic/yabr/TestCase", "testIntField", "I"));
            bytecode.addGetStatic(fieldRefIndex);
            bytecode.addReturn(ReturnType.IRETURN); // IRETURN opcode
            bytecode.finalizeBytecode();

            classFile.rebuild();
            System.out.println(classFile);
        }
    }
}
