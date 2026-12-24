package com.tonic.yabr.demo.ast;

import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.decompile.ClassDecompiler;
import com.tonic.yabr.analysis.source.decompile.DecompilerConfig;
import com.tonic.yabr.analysis.source.decompile.TransformPreset;
import com.tonic.yabr.analysis.source.emit.IdentifierMode;
import com.tonic.yabr.analysis.source.emit.SourceEmitter;
import com.tonic.yabr.analysis.source.emit.SourceEmitterConfig;
import com.tonic.yabr.analysis.source.recovery.MethodRecoverer;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.ConstantInstruction;
import com.tonic.yabr.analysis.ssa.value.LongConstant;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Demo showing decompilation of a single class file to Java source with configurable presets.
 */
public class Decompile
{

    /**
     * Decompiles the given class file and prints the recovered source.
     * @param args class file path plus optional --simple, --fqn, and --preset=NAME flags
     * @throws Exception if the class file cannot be read or decompilation fails
     */
    public static void main(String[] args) throws Exception
    {
        if (args.length < 1)
        {
            System.out.println("Usage: Decompile <path-to-class-file> [options]");
            System.out.println();
            System.out.println("Options:");
            System.out.println("  --simple       Use simple class names (default)");
            System.out.println("  --fqn          Use fully qualified class names");
            System.out.println("  --preset=NAME  Use transform preset: none, minimal, standard, aggressive");
            return;
        }

        String classPath = null;
        TransformPreset preset = TransformPreset.NONE;

        for (String arg : args)
        {
            if (!arg.startsWith("--"))
            {
                classPath = arg;
            }
        }

        if (classPath == null)
        {
            System.err.println("Error: No class file specified");
            return;
        }

        ClassFile cf = ClassPool.getDefault().loadClass(new FileInputStream(classPath));

        for (MethodEntry method : cf.getMethods())
        {
            if (method.getCodeAttribute() == null) continue;

            SSA ssa = new SSA(cf.getConstPool());
            IRMethod irMethod = ssa.lift(method);
            if (irMethod == null) continue;

            boolean has1000L = irMethod.getBlocks().stream()
                    .flatMap(b -> b.getInstructions().stream())
                    .anyMatch(insn -> {
                        if (insn instanceof ConstantInstruction)
                        {
                            ConstantInstruction ci = (ConstantInstruction) insn;
                            if (ci.getConstant() instanceof LongConstant)
                            {
                                LongConstant lc = (LongConstant) ci.getConstant();
                                return lc.getValue().equals(1000L);
                            }
                        }
                        return false;
                    });

            if (has1000L)
            {
                System.out.println("# Found: " + method.getName() + method.getDesc());
                BlockStmt ast = MethodRecoverer.recoverMethod(irMethod, method);
                System.out.println(SourceEmitter.emit(ast));
                System.out.println("\n\n");
            }
        }

        // Configure the emitter - always resolve bootstrap methods and use unicode escaping
        SourceEmitterConfig emitterConfig = SourceEmitterConfig.builder()
                .useFullyQualifiedNames(false)
                .alwaysUseBraces(true)
                .useVarKeyword(false)
                .identifierMode(IdentifierMode.UNICODE_ESCAPE)
                .resolveBootstrapMethods(true)
                .build();

        // Configure decompiler with preset
        DecompilerConfig decompilerConfig = DecompilerConfig.builder()
                .emitterConfig(emitterConfig)
                .preset(preset)
                .build();

        // Decompile and print
        System.out.println("Decompiling class: " + cf.getClassName());
        String source = new ClassDecompiler(cf, decompilerConfig).decompile();
        String name = cf.getClassName().replace("/", ".") + ".java";
        Files.writeString(Path.of(name), source);

        System.out.println("Decompiled with preset: " + preset);
        System.out.println("Output written to: " + name);
    }
}
