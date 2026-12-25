package com.tonic.yabr.demo;

import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.analysis.DominatorTree;
import com.tonic.yabr.analysis.ssa.analysis.LoopAnalysis;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.FileInputStream;

/**
 * Debug demo showing the block-to-loop mapping computed for one method of a class file.
 */
public class DebugLoopMapping
{
    /**
     * Lifts the named method to IR and prints which loop each block belongs to.
     * @param args class file path followed by the method name
     * @throws Exception if the class file cannot be read or parsed
     */
    public static void main(String[] args) throws Exception
    {
        if (args.length < 2)
        {
            System.out.println("Usage: DebugLoopMapping <classfile> <methodName>");
            return;
        }

        ClassFile cf = ClassPool.getDefault().loadClass(new FileInputStream(args[0]));
        ConstPool constPool = cf.getConstPool();
        String methodName = args[1];

        for (MethodEntry method : cf.getMethods())
        {
            if (method.getName().equals(methodName))
            {
                System.out.println("=== Method: " + method.getName() + " ===");

                SSA ssa = new SSA(constPool);
                IRMethod irMethod = ssa.lift(method);

                DominatorTree domTree = new DominatorTree(irMethod);
                domTree.compute();

                LoopAnalysis loopAnalysis = new LoopAnalysis(irMethod, domTree);
                loopAnalysis.compute();

                System.out.println("\n=== All loops in order ===");
                int i = 0;
                for (LoopAnalysis.Loop loop : loopAnalysis.getLoops())
                {
                    System.out.println("Loop " + i++ + ": header=" + loop.getHeader().getName() +
                        " blocks=" + loop.getBlocks().stream().map(IRBlock::getName).collect(java.util.stream.Collectors.toList()));
                }

                System.out.println("\n=== Check B82 ===");
                IRBlock b82 = null;
                for (IRBlock block : irMethod.getBlocks())
                {
                    if (block.getName().equals("B82"))
                    {
                        b82 = block;
                        break;
                    }
                }

                if (b82 != null)
                {
                    System.out.println("isLoopHeader(B82): " + loopAnalysis.isLoopHeader(b82));
                    LoopAnalysis.Loop loop = loopAnalysis.getLoop(b82);
                    if (loop != null)
                    {
                        System.out.println("getLoop(B82) returns: header=" + loop.getHeader().getName() +
                            " blocks=" + loop.getBlocks().stream().map(IRBlock::getName).collect(java.util.stream.Collectors.toList()));
                    }
                    else
                    {
                        System.out.println("getLoop(B82) returns null!");
                    }
                }
                break;
            }
        }
    }
}
