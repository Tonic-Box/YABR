package com.tonic.yabr.demo.ast;

import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.analysis.LoopAnalysis;
import com.tonic.yabr.analysis.ssa.analysis.DominatorTree;
import com.tonic.yabr.analysis.source.recovery.StructuralAnalyzer;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import java.io.FileInputStream;

/**
 * Debug demo showing IR, loop, and structural analysis output for one method of a class file.
 */
public class DebugMethod
{
    /**
     * Lifts the named method to IR and prints its analysis details.
     * @param args class file path followed by the method name
     * @throws Exception if the class file cannot be read or parsed
     */
    public static void main(String[] args) throws Exception
    {
        String classPath = args[0];
        String methodName = args[1];

        ClassPool pool = ClassPool.getDefault();
        ClassFile cf = pool.loadClass(new FileInputStream(classPath));

        MethodEntry method = null;
        for (MethodEntry m : cf.getMethods())
        {
            if (m.getName().equals(methodName))
            {
                method = m;
                break;
            }
        }

        if (method == null)
        {
            System.out.println("Method not found: " + methodName);
            return;
        }

        SSA ssa = new SSA(cf.getConstPool());
        IRMethod ir = ssa.lift(method);

        DominatorTree domTree = new DominatorTree(ir);
        domTree.compute();

        LoopAnalysis loops = new LoopAnalysis(ir, domTree);
        loops.compute();

        StructuralAnalyzer analyzer = new StructuralAnalyzer(ir, domTree, loops);
        analyzer.analyze();

        System.out.println("=== Structural Analysis ===");
        for (IRBlock block : ir.getBlocks())
        {
            var info = analyzer.getRegionInfo(block);
            if (info != null)
            {
                System.out.println("\nBlock " + block.getId() + ": " + info.getType());
                if (info.getLoopBody() != null)
                {
                    System.out.println("  Loop body: Block " + info.getLoopBody().getId());
                }
                if (info.getLoopExit() != null)
                {
                    System.out.println("  Loop exit: Block " + info.getLoopExit().getId());
                }
                if (info.getLoop() != null)
                {
                    System.out.println("  Loop blocks: " + info.getLoop().getBlocks().stream()
                        .map(b -> String.valueOf(b.getId()))
                        .collect(java.util.stream.Collectors.toList()));
                }
                if (info.getThenBlock() != null)
                {
                    System.out.println("  Then block: Block " + info.getThenBlock().getId());
                }
                if (info.getElseBlock() != null)
                {
                    System.out.println("  Else block: Block " + info.getElseBlock().getId());
                }
                if (info.getMergeBlock() != null)
                {
                    System.out.println("  Merge block: Block " + info.getMergeBlock().getId());
                }
            }
        }

        System.out.println("\n=== IR Blocks ===");
        for (IRBlock block : ir.getBlocks())
        {
            System.out.println("\nBlock " + block.getId() + ":");
            System.out.println("  Successors: " + block.getSuccessors().stream().map(b -> String.valueOf(b.getId())).collect(java.util.stream.Collectors.toList()));
            System.out.println("  Predecessors: " + block.getPredecessors().stream().map(b -> String.valueOf(b.getId())).collect(java.util.stream.Collectors.toList()));
            System.out.println("  Is loop header: " + loops.isLoopHeader(block));
            if (loops.isLoopHeader(block))
            {
                loops.getLoops().stream().filter(l -> l.getHeader() == block).findFirst().ifPresent(loop -> System.out.println("  Loop blocks: " + loop.getBlocks().stream().map(b -> String.valueOf(b.getId())).collect(java.util.stream.Collectors.toList())));
            }
            System.out.println("  Instructions:");
            for (IRInstruction instr : block.getInstructions())
            {
                System.out.println("    " + instr);
            }
        }
    }
}
