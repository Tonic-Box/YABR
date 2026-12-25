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
 * Debug demo showing which natural loops are detected in one method of a class file.
 */
public class DebugLoopDetection
{
    /**
     * Lifts the named method to IR and prints the detected loops.
     * @param args class file path followed by the method name
     * @throws Exception if the class file cannot be read or parsed
     */
    public static void main(String[] args) throws Exception
    {
        if (args.length < 2)
        {
            System.out.println("Usage: DebugLoopDetection <classfile> <methodName>");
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

                System.out.println("\n=== Loops ===");
                for (LoopAnalysis.Loop loop : loopAnalysis.getLoops())
                {
                    IRBlock header = loop.getHeader();
                    System.out.println("Loop header: " + header.getName());
                    System.out.println("  Blocks: " + loop.getBlocks().stream().map(IRBlock::getName).collect(java.util.stream.Collectors.toList()));
                    System.out.println("  Header predecessors: " + header.getPredecessors().stream().map(IRBlock::getName).collect(java.util.stream.Collectors.toList()));
                    
                    boolean hasExternalPred = false;
                    for (IRBlock pred : header.getPredecessors())
                    {
                        if (!loop.contains(pred))
                        {
                            System.out.println("    Pred " + pred.getName() + " is OUTSIDE loop");
                            hasExternalPred = true;
                        }
                        else
                        {
                            System.out.println("    Pred " + pred.getName() + " is INSIDE loop");
                        }
                    }
                    System.out.println("  isDoWhile would return: " + !hasExternalPred);
                }
                break;
            }
        }
    }
}
