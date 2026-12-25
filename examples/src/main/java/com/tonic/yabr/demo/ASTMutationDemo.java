package com.tonic.yabr.demo;
import com.tonic.yabr.analysis.ClassFactory;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.source.ast.expr.*;
import com.tonic.yabr.analysis.source.ast.stmt.*;
import com.tonic.yabr.analysis.source.emit.SourceEmitter;
import com.tonic.yabr.analysis.source.lower.ASTLowerer;
import com.tonic.yabr.analysis.source.recovery.MethodRecoverer;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.ClassFileUtil;
import com.tonic.yabr.util.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Demo showing round-trip AST mutation: lift a class to IR, recover and mutate the AST, lower back to bytecode, and run the result.
 */
public class ASTMutationDemo
{

    private static final String OUTPUT_DIR = "C:\\test\\mutation";

    /**
     * Runs the AST mutation demo end to end.
     * @param args unused
     * @throws Exception if loading, mutation, or execution of the class fails
     */
    public static void main(String[] args) throws Exception
    {
        Logger.setLog(false);

        System.out.println("===========================================");
        System.out.println("      AST Mutation Demo");
        System.out.println("===========================================");
        System.out.println();

        ClassPool classPool = ClassPool.getDefault();

        try (InputStream is = ASTMutationDemo.class.getResourceAsStream("SSAShowcase.class"))
        {
            if (is == null)
            {
                throw new IOException("Resource 'SSAShowcase.class' not found.");
            }

            ClassFile classFile = classPool.loadClass(is);
            ConstPool constPool = classFile.getConstPool();

            System.out.println("Loaded class: " + classFile.getClassName());
            System.out.println();

            // Find a simple method to mutate
            MethodEntry targetMethod = null;
            for (MethodEntry method : classFile.getMethods())
            {
                if (method.getName().equals("constantFolding"))
                {
                    targetMethod = method;
                    break;
                }
            }

            if (targetMethod == null)
            {
                System.err.println("Could not find 'constantFolding' method");
                return;
            }

            demonstrateMutation(targetMethod, constPool, classFile, classPool);
        }
    }

    private static void demonstrateMutation(MethodEntry method, ConstPool constPool, ClassFile classFile, ClassPool classPool) throws Exception
    {
        System.out.println("--- Method: " + method.getName() + method.getDesc() + " ---");
        System.out.println();

        // Step 1: Lift bytecode to SSA-form IR
        System.out.println("Step 1: Lift bytecode to IR");
        SSA ssa = new SSA(constPool);
        IRMethod irMethod = ssa.lift(method);
        System.out.println("  Blocks: " + irMethod.getBlocks().size());
        System.out.println();

        // Step 2: Recover AST from IR
        System.out.println("Step 2: Recover AST from IR");
        MethodRecoverer recoverer = new MethodRecoverer(irMethod, method);
        BlockStmt originalAst = recoverer.recover();
        String originalSource = SourceEmitter.emit(originalAst);
        System.out.println("  Original AST:");
        printIndented(originalSource, "    ");
        System.out.println();

        // Step 3: Mutate the AST
        System.out.println("Step 3: Mutate the AST");
        BlockStmt mutatedAst = mutateAst(originalAst);
        String mutatedSource = SourceEmitter.emit(mutatedAst);
        System.out.println("  Mutated AST:");
        printIndented(mutatedSource, "    ");
        System.out.println();

        // Step 4: Lower AST back to IR
        System.out.println("Step 4: Lower AST back to IR");
        ASTLowerer astLowerer = new ASTLowerer(constPool, classPool);
        astLowerer.replaceBody(mutatedAst, irMethod);
        System.out.println("  New IR blocks: " + irMethod.getBlocks().size());
        System.out.println();

        // Step 5: Lower IR to bytecode
        System.out.println("Step 5: Lower IR to bytecode");
        ssa.lower(irMethod, method);
        CodeWriter cw = new CodeWriter(method);
        System.out.println("  Bytecode size: " + cw.getBytecode().length + " bytes");
        System.out.println();

        // Step 6: Export modified class
        System.out.println("Step 6: Export modified class file");
        String newClassName = "SSAShowcase_Mutated";
        classFile.setClassName(newClassName);
        ClassFactory.computeFrames(classFile);
        classFile.rebuild();

        // Ensure output directory exists
        Path outputPath = Path.of(OUTPUT_DIR);
        Files.createDirectories(outputPath);

        ClassFileUtil.saveClassFile(classFile.write(), OUTPUT_DIR, newClassName);
        System.out.println("  Saved to: " + OUTPUT_DIR + "\\" + newClassName + ".class");
        System.out.println();

        // Step 7: Load and run the modified class
        System.out.println("Step 7: Run the modified class");
        runModifiedClass(newClassName);
    }

    /**
     * Mutates the AST by finding all integer literals with value 10 and changing to 100.
     */
    private static BlockStmt mutateAst(BlockStmt ast)
    {
        // Traverse all statements and mutate expressions
        for (Statement stmt : ast.getStatements())
        {
            mutateStatement(stmt);
        }
        return ast;
    }

    private static void mutateStatement(Statement stmt)
    {
        if (stmt instanceof ReturnStmt)
        {
            ReturnStmt returnStmt = (ReturnStmt) stmt;
            if (returnStmt.getValue() != null)
            {
                mutateExpression(returnStmt.getValue());
            }
        }
        else if (stmt instanceof VarDeclStmt)
        {
            VarDeclStmt varDecl = (VarDeclStmt) stmt;
            if (varDecl.getInitializer() != null)
            {
                mutateExpression(varDecl.getInitializer());
            }
        }
        else if (stmt instanceof ExprStmt)
        {
            ExprStmt exprStmt = (ExprStmt) stmt;
            mutateExpression(exprStmt.getExpression());
        }
        else if (stmt instanceof BlockStmt)
        {
            BlockStmt block = (BlockStmt) stmt;
            for (Statement s : block.getStatements())
            {
                mutateStatement(s);
            }
        }
        else if (stmt instanceof IfStmt)
        {
            IfStmt ifStmt = (IfStmt) stmt;
            mutateExpression(ifStmt.getCondition());
            mutateStatement(ifStmt.getThenBranch());
            if (ifStmt.getElseBranch() != null)
            {
                mutateStatement(ifStmt.getElseBranch());
            }
        }
        else if (stmt instanceof WhileStmt)
        {
            WhileStmt whileStmt = (WhileStmt) stmt;
            mutateExpression(whileStmt.getCondition());
            mutateStatement(whileStmt.getBody());
        }
        else if (stmt instanceof ForStmt)
        {
            ForStmt forStmt = (ForStmt) stmt;
            for (Statement init : forStmt.getInit())
            {
                mutateStatement(init);
            }
            if (forStmt.getCondition() != null)
            {
                mutateExpression(forStmt.getCondition());
            }
            for (Expression update : forStmt.getUpdate())
            {
                mutateExpression(update);
            }
            mutateStatement(forStmt.getBody());
        }
    }

    private static void mutateExpression(Expression expr)
    {
        if (expr instanceof LiteralExpr)
        {
            LiteralExpr literal = (LiteralExpr) expr;
            Object value = literal.getValue();
            if (value instanceof Integer)
            {
                Integer intVal = (Integer) value;
                if (intVal == 10)
                {
                    // Mutate: change 10 to 100
                    System.out.println("  Mutation: literal 10 -> 100");
                    literal.setValue(100);
                }
            }
        }
        else if (expr instanceof BinaryExpr)
        {
            BinaryExpr binary = (BinaryExpr) expr;
            mutateExpression(binary.getLeft());
            mutateExpression(binary.getRight());
        }
        else if (expr instanceof UnaryExpr)
        {
            UnaryExpr unary = (UnaryExpr) expr;
            mutateExpression(unary.getOperand());
        }
        else if (expr instanceof CastExpr)
        {
            CastExpr cast = (CastExpr) expr;
            mutateExpression(cast.getExpression());
        }
        else if (expr instanceof TernaryExpr)
        {
            TernaryExpr ternary = (TernaryExpr) expr;
            mutateExpression(ternary.getCondition());
            mutateExpression(ternary.getThenExpr());
            mutateExpression(ternary.getElseExpr());
        }
        else if (expr instanceof MethodCallExpr)
        {
            MethodCallExpr call = (MethodCallExpr) expr;
            for (Expression arg : call.getArguments())
            {
                mutateExpression(arg);
            }
        }
        else if (expr instanceof ArrayAccessExpr)
        {
            ArrayAccessExpr arrayAccess = (ArrayAccessExpr) expr;
            mutateExpression(arrayAccess.getArray());
            mutateExpression(arrayAccess.getIndex());
        }
    }

    private static void runModifiedClass(String className)
    {
        try
        {
            // Create a URL class loader to load the modified class
            Path classDir = Path.of(OUTPUT_DIR);
            URL[] urls = {classDir.toUri().toURL()};
            URLClassLoader classLoader = new URLClassLoader(urls, null);

            Class<?> modifiedClass = classLoader.loadClass(className);
            System.out.println("  Loaded class: " + modifiedClass.getName());

            Object instance = modifiedClass.getDeclaredConstructor().newInstance();

            // Find and invoke the constantFolding method
            Method targetMethod = modifiedClass.getMethod("constantFolding");
            Object result = targetMethod.invoke(instance);
            System.out.println("  Result of constantFolding(): " + result);

            if (result instanceof Integer)
            {
                int intResult = (int) result;
                // Original: (10 + 20) * 2 - 10 = 50
                // After mutation (10->100): (100 + 20) * 2 - 100 = 140
                System.out.println();
                if (intResult == 140)
                {
                    System.out.println("  SUCCESS: Mutation verified!");
                    System.out.println("  Original: (10 + 20) * 2 - 10 = 50");
                    System.out.println("  Mutated:  (100 + 20) * 2 - 100 = 140");
                }
                else if (intResult == 50)
                {
                    System.out.println("  FAILED: Mutation did not take effect, original value returned");
                }
                else
                {
                    System.out.println("  Result: " + intResult);
                }
            }

            classLoader.close();
        }
        catch (Exception e)
        {
            System.err.println("  Error running modified class: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void printIndented(String text, String indent)
    {
        for (String line : text.split("\n"))
        {
            System.out.println(indent + line);
        }
    }
}
