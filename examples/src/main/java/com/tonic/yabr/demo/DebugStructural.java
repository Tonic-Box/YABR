package com.tonic.yabr.demo;

import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.analysis.DominatorTree;
import com.tonic.yabr.analysis.ssa.analysis.LoopAnalysis;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.source.recovery.StructuralAnalyzer;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.FileInputStream;

/**
 * Debug demo showing structural analysis output (loops and regions) for one method of a class file.
 */
public class DebugStructural
{
    /**
     * Lifts the named method to IR and prints its structural analysis.
     * @param args class file path followed by the method name
     * @throws Exception if the class file cannot be read or parsed
     */
    public static void main(String[] args) throws Exception
    {
        if (args.length < 2)
        {
            System.out.println("Usage: DebugStructural <classfile> <methodName>");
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

                System.out.println("\n=== Loop Analysis ===");
                for (LoopAnalysis.Loop loop : loopAnalysis.getLoops())
                {
                    System.out.println("Loop header: " + loop.getHeader().getName());
                    System.out.println("  Blocks: " + loop.getBlocks().stream().map(IRBlock::getName).collect(java.util.stream.Collectors.toList()));
                }

                StructuralAnalyzer analyzer = new StructuralAnalyzer(irMethod, domTree, loopAnalysis);
                analyzer.analyze();

                System.out.println("\n=== Region Info ===");
                for (IRBlock block : irMethod.getBlocks())
                {
                    StructuralAnalyzer.RegionInfo info = analyzer.getRegionInfo(block);
                    if (info != null)
                    {
                        System.out.println(block.getName() + ": " + info.getType() +
                            (info.getLoopBody() != null ? " body=" + info.getLoopBody().getName() : "") +
                            (info.getLoopExit() != null ? " exit=" + info.getLoopExit().getName() : "") +
                            (info.isConditionNegated() ? " NEGATED" : ""));
                    }
                }
                break;
            }
        }
    }
}
