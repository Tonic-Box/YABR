package com.tonic.yabr.demo;
import com.tonic.yabr.analysis.ClassFactory;

import com.tonic.yabr.analysis.Bytecode;
import com.tonic.yabr.analysis.instruction.MethodReturnInstruction;
import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;
import com.tonic.yabr.parser.visitor.AbstractClassVisitor;
import com.tonic.yabr.parser.*;
import com.tonic.yabr.util.AccessBuilder;
import com.tonic.yabr.util.Logger;
import java.io.IOException;
import java.util.ArrayList;

/**
 * Demo showing the class and bytecode visitor pattern over a generated class.
 */
public class TestVisitor
{
    private static final int classAccess = new AccessBuilder()
            .setPublic()
            .build();
    private static final int staticAccessPrivate = new AccessBuilder()
            .setPrivate()
            .setStatic()
            .build();

    private static final int accessPrivate = new AccessBuilder()
            .setPrivate()
            .build();

    /**
     * Generates a class with fields and accessors, then walks it with a class visitor.
     * @param args unused
     * @throws IOException if class generation fails
     */
    public static void main(String[] args) throws IOException
    {
        Logger.setLog(false);
        ClassPool classPool = ClassPool.getDefault();
        ClassFile classFile = ClassFactory.createClass(classPool, "com/tonic/yabr/ANewClass", classAccess);

        FieldEntry staticField = classFile.createNewField(staticAccessPrivate, "testStaticIntField", "I", new ArrayList<>());
        ClassFactory.setFieldInitialValue(classFile, staticField, 12);
        ClassFactory.generateGetter(classFile, staticField, true);
        ClassFactory.generateSetter(classFile, staticField, true);

        FieldEntry field = classFile.createNewField(accessPrivate, "testIntField", "I", new ArrayList<>());
        ClassFactory.setFieldInitialValue(classFile, field, 54);
        ClassFactory.generateGetter(classFile, field, false);
        ClassFactory.generateSetter(classFile, field, false);

        //compile our changes in memory
        classFile.rebuild();

        classFile.accept(new TestClassVisitor());

        //compile our changes in memory
        classFile.rebuild();

        System.out.println(classFile);

        //save the class file to disc
        //ClassFileUtil.saveClassFile(classFile.write(), "C:\\test\\new", "ANewClass");
    }

    /**
     * A class visitor that passes each method in the class to the TestBytecodeVisitor.
     */
    public static final class TestClassVisitor extends AbstractClassVisitor
    {
        private final TestBytecodeVisitor bytecodeVisitor = new TestBytecodeVisitor();
        @Override
        public void visitMethod(MethodEntry methodEntry)
        {
            super.visitMethod(methodEntry);
            if(methodEntry.getName().contains("lambda$") || methodEntry.getName().startsWith("<"))
                return;

            try
            {
                bytecodeVisitor.process(methodEntry);
            }
            catch (IOException e)
            {
                throw new RuntimeException(e);
            }
        }

        @Override
        public void visitField(FieldEntry fieldEntry)
        {
            super.visitField(fieldEntry);
        }
    }

    /**
     * A bytecode visitor that adds a System.out.println call at each method exit point.
     */
    public static final class TestBytecodeVisitor extends AbstractBytecodeVisitor
    {
        /**
         * we add a sout call to each exit point of the method just before the return instruction
         * @param instruction the return instruction
         */
        @Override
        public void visit(MethodReturnInstruction instruction)
        {
            super.visit(instruction);
            Bytecode bytecode = new Bytecode(codeWriter);
            bytecode.setInsertBefore(true);
            if(method.isVoidReturn())
                bytecode.setInsertBeforeOffset(instruction.getOffset());
            bytecode.addGetStatic("java/lang/System", "out", "Ljava/io/PrintStream;");
            bytecode.addLdc("Hello, World!");
            bytecode.addInvokeVirtual("java/io/PrintStream", "println", "(Ljava/lang/String;)V");
            try
            {
                bytecode.finalizeBytecode();
            }
            catch (IOException e)
            {
                throw new RuntimeException(e);
            }
        }
    }
}
