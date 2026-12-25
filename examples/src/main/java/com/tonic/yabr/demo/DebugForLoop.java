package com.tonic.yabr.demo;

import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.analysis.DominatorTree;
import com.tonic.yabr.analysis.ssa.analysis.LoopAnalysis;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.BinaryOp;
import com.tonic.yabr.analysis.ssa.ir.BinaryOpInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.FileInputStream;

/**
 * Debug demo showing the IR and loop analysis details relevant to for-loop recovery in one method.
 */
public class DebugForLoop
{
    /**
     * Lifts the named method to IR and prints its loop analysis.
     * @param args class file path followed by the method name
     * @throws Exception if the class file cannot be read or parsed
     */
    public static void main(String[] args) throws Exception
    {
        if (args.length < 2)
        {
            System.out.println("Usage: DebugForLoop <classfile> <methodName>");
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

                for (LoopAnalysis.Loop loop : loopAnalysis.getLoops())
                {
                    IRBlock header = loop.getHeader();
                    System.out.println("\nLoop header: " + header.getName());
                    
                    for (IRBlock block : loop.getBlocks())
                    {
                        if (block == header) continue;
                        System.out.println("  Checking block " + block.getName());
                        System.out.println("    Successors: " + block.getSuccessors().stream().map(IRBlock::getName).collect(java.util.stream.Collectors.toList()));
                        
                        for (IRBlock succ : block.getSuccessors())
                        {
                            if (succ == header)
                            {
                                System.out.println("    Has back-edge to header");
                                boolean hasIncrement = false;
                                for (IRInstruction instr : block.getInstructions())
                                {
                                    if (instr instanceof BinaryOpInstruction)
                                    {
                                        BinaryOpInstruction binOp = (BinaryOpInstruction) instr;
                                        BinaryOp op = binOp.getOp();
                                        System.out.println("      Found BinaryOp: " + op);
                                        if (op == BinaryOp.ADD || op == BinaryOp.SUB)
                                        {
                                            hasIncrement = true;
                                        }
                                    }
                                }
                                System.out.println("    hasIncrement: " + hasIncrement);
                            }
                        }
                    }
                }
                break;
            }
        }
    }
}
