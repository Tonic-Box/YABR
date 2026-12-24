package com.tonic.yabr.demo;

import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.llvm.LlvmLowering;
import com.tonic.yabr.analysis.ssa.llvm.LlvmLoweringConfig;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.FileInputStream;

/**
 * Demo showing each method of a class lowered from SSA to LLVM IR under the full object/runtime model.
 */
public final class LlvmLoweringDemo
{

    /**
     * Lowers every method of the given class file to LLVM IR, reporting any that cannot be lowered.
     * @param args class file path
     * @throws Exception if the class file cannot be read or parsed
     */
    public static void main(String[] args) throws Exception
    {
        if (args.length < 1)
        {
            System.out.println("Usage: LlvmLoweringDemo <path-to-class-file>");
            return;
        }
        ClassFile cf = ClassPool.getDefault().loadClass(new FileInputStream(args[0]));
        LlvmLowering llvm = new LlvmLowering(LlvmLoweringConfig.fullObjectModel());

        for (MethodEntry method : cf.getMethods())
        {
            if (method.getCodeAttribute() == null)
            {
                continue;
            }
            IRMethod ir = new SSA(cf.getConstPool()).lift(method);
            if (ir == null)
            {
                continue;
            }
            String header = "; ---- " + method.getName() + method.getDesc() + " ----";
            try
            {
                System.out.println(header);
                System.out.println(llvm.lower(ir));
            }
            catch (UnsupportedOperationException e)
            {
                System.out.println(header + " [skipped: " + e.getMessage() + "]");
            }
            System.out.println();
        }
    }
}
