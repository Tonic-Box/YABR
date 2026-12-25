package com.tonic.yabr.analysis.ssa.transform;

import com.tonic.yabr.analysis.ssa.analysis.DominatorTree;
import com.tonic.yabr.analysis.ssa.analysis.LoopAnalysis;
import com.tonic.yabr.analysis.ssa.cfg.EdgeType;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.*;
import com.tonic.yabr.analysis.ssa.value.SSAValue;
import com.tonic.yabr.analysis.ssa.value.Value;

import java.util.*;

/**
 * Merges duplicate blocks created by node splitting while preserving reducibility.
 */
public class DuplicateBlockMerging implements IRTransform
{

    private static final int MAX_MERGES = 50;

    private final boolean aggressive;

    /**
     * Creates the pass in conservative mode.
     */
    public DuplicateBlockMerging()
    {
        this(false);
    }

    /**
     * Creates the pass.
     *
     * @param aggressive true to merge candidates that the conservative mode leaves alone
     */
    public DuplicateBlockMerging(boolean aggressive)
    {
        this.aggressive = aggressive;
    }

    @Override
    public String getName()
    {
        return "DuplicateBlockMerging";
    }

    @Override
    public boolean run(IRMethod method)
    {
        boolean changed = false;
        boolean merged;
        int mergeCount = 0;

        do
        {
            if (mergeCount >= MAX_MERGES)
            {
                break;
            }

            merged = false;
            DominatorTree domTree = new DominatorTree(method);
            domTree.compute();
            LoopAnalysis loops = new LoopAnalysis(method, domTree);
            loops.compute();

            Map<String, List<IRBlock>> candidates = findCandidates(method);

            outer:
            for (List<IRBlock> group : candidates.values())
            {
                if (group.size() < 2) continue;
                for (int i = 0; i < group.size() - 1; i++)
                {
                    for (int j = i + 1; j < group.size(); j++)
                    {
                        if (isMergeSafe(group.get(i), group.get(j), domTree, loops))
                        {
                            mergeBlocks(group.get(i), group.get(j), method);
                            merged = true;
                            changed = true;
                            mergeCount++;
                            break outer;
                        }
                    }
                }
            }
        } while (merged);

        return changed;
    }

    private Map<String, List<IRBlock>> findCandidates(IRMethod method)
    {
        Map<String, List<IRBlock>> groups = new HashMap<>();
        for (IRBlock block : method.getBlocks())
        {
            if (block == method.getEntryBlock()) continue;
            String sig = computeBlockSignature(block);
            groups.computeIfAbsent(sig, k -> new ArrayList<>()).add(block);
        }
        return groups;
    }

    private String computeBlockSignature(IRBlock block)
    {
        StringBuilder sb = new StringBuilder();
        for (IRInstruction instr : block.getInstructions())
        {
            sb.append(getInstructionSignature(instr)).append(";");
        }
        IRInstruction term = block.getTerminator();
        if (term != null)
        {
            sb.append("T:").append(getTerminatorSignature(term));
        }
        // Two blocks are duplicates only if they transfer control to the same successors. The
        // terminator signature omits branch targets, so encode each successor's edge type and id:
        // otherwise a chain of blocks with identical instructions but different targets (e.g. the
        // `getstatic $assertionsDisabled; ifne <next>` precheck of each assert in a chain, each
        // branching to a different next assert) would share a signature and be merged, collapsing
        // the distinct edges into a spurious self-loop that recovers as `do {} while (...)`.
        List<String> successors = new ArrayList<>();
        for (IRBlock succ : block.getSuccessors())
        {
            successors.add(block.getEdgeType(succ) + ":" + succ.getId());
        }
        Collections.sort(successors);
        sb.append("|S:").append(successors);
        return sb.toString();
    }

    private String getInstructionSignature(IRInstruction instr)
    {
        if (instr instanceof BinaryOpInstruction)
        {
            BinaryOpInstruction bin = (BinaryOpInstruction) instr;
            return "BIN:" + bin.getOp();
        }
        else if (instr instanceof UnaryOpInstruction)
        {
            UnaryOpInstruction un = (UnaryOpInstruction) instr;
            return "UN:" + un.getOp();
        }
        else if (instr instanceof LoadLocalInstruction)
        {
            LoadLocalInstruction ld = (LoadLocalInstruction) instr;
            return "LD:" + ld.getLocalIndex();
        }
        else if (instr instanceof StoreLocalInstruction)
        {
            StoreLocalInstruction st = (StoreLocalInstruction) instr;
            return "ST:" + st.getLocalIndex();
        }
        else if (instr instanceof FieldAccessInstruction)
        {
            FieldAccessInstruction fa = (FieldAccessInstruction) instr;
            String prefix = fa.isLoad() ? "FLD:" : "FST:";
            return prefix + fa.getOwner() + "." + fa.getName();
        }
        else if (instr instanceof ArrayAccessInstruction)
        {
            ArrayAccessInstruction aa = (ArrayAccessInstruction) instr;
            return aa.isLoad() ? "ALD" : "AST";
        }
        else if (instr instanceof InvokeInstruction)
        {
            InvokeInstruction inv = (InvokeInstruction) instr;
            return "INV:" + inv.getOwner() + "." + inv.getName() + inv.getDescriptor();
        }
        else if (instr instanceof NewInstruction)
        {
            NewInstruction nw = (NewInstruction) instr;
            return "NEW:" + nw.getClassName();
        }
        else if (instr instanceof NewArrayInstruction)
        {
            NewArrayInstruction na = (NewArrayInstruction) instr;
            return "NEWA:" + na.getElementType();
        }
        else if (instr instanceof TypeCheckInstruction)
        {
            TypeCheckInstruction tc = (TypeCheckInstruction) instr;
            String prefix = tc.isCast() ? "CAST:" : "IOF:";
            return prefix + tc.getTargetType();
        }
        else if (instr instanceof PhiInstruction)
        {
            return "PHI";
        }
        else if (instr instanceof ConstantInstruction)
        {
            ConstantInstruction c = (ConstantInstruction) instr;
            return "CONST:" + c.getConstant();
        }
        else if (instr instanceof SimpleInstruction)
        {
            SimpleInstruction simple = (SimpleInstruction) instr;
            return "SIMPLE:" + simple.getOp();
        }
        return instr.getClass().getSimpleName();
    }

    private String getTerminatorSignature(IRInstruction term)
    {
        if (term instanceof SimpleInstruction)
        {
            SimpleInstruction simple = (SimpleInstruction) term;
            return simple.getOp().name();
        }
        else if (term instanceof BranchInstruction)
        {
            BranchInstruction br = (BranchInstruction) term;
            return "BR:" + br.getCondition();
        }
        else if (term instanceof SwitchInstruction)
        {
            SwitchInstruction sw = (SwitchInstruction) term;
            return "SW:" + sw.getCases().size();
        }
        else if (term instanceof ReturnInstruction)
        {
            ReturnInstruction ret = (ReturnInstruction) term;
            return "RET:" + (ret.isVoidReturn() ? "V" : "R");
        }
        return term.getClass().getSimpleName();
    }

    private boolean isMergeSafe(IRBlock b1, IRBlock b2, DominatorTree domTree, LoopAnalysis loops)
    {
        Set<IRBlock> preds1 = new HashSet<>(b1.getPredecessors());
        Set<IRBlock> preds2 = new HashSet<>(b2.getPredecessors());
        Set<IRBlock> allPreds = new HashSet<>();
        allPreds.addAll(preds1);
        allPreds.addAll(preds2);

        for (IRBlock pred : allPreds)
        {
            boolean dominatesAll = true;
            for (IRBlock other : allPreds)
            {
                if (other != pred && !domTree.dominates(pred, other))
                {
                    dominatesAll = false;
                    break;
                }
            }
            if (dominatesAll) return true;
        }

        if (!aggressive) return false;

        LoopAnalysis.Loop loop1 = loops.getLoop(b1);
        LoopAnalysis.Loop loop2 = loops.getLoop(b2);

        if (loop1 != loop2) return false;

        for (IRBlock pred : allPreds)
        {
            LoopAnalysis.Loop predLoop = loops.getLoop(pred);
            if (predLoop != loop1)
            {
                int entriesFromOutside = 0;
                for (IRBlock p : allPreds)
                {
                    if (loops.getLoop(p) != loop1) entriesFromOutside++;
                }
                if (entriesFromOutside > 1) return false;
            }
        }
        return true;
    }

    private void mergeBlocks(IRBlock survivor, IRBlock duplicate, IRMethod method)
    {
        if (survivor == duplicate) return;

        Map<Value, Value> valueMap = buildValueMapping(survivor, duplicate);

        for (IRBlock pred : new ArrayList<>(duplicate.getPredecessors()))
        {
            EdgeType edgeType = pred.getEdgeType(duplicate);
            IRInstruction term = pred.getTerminator();
            if (term != null)
            {
                term.replaceTarget(duplicate, survivor);
            }
            pred.removeSuccessor(duplicate);
            pred.addSuccessor(survivor, edgeType);
        }

        updatePhisForMerge(survivor, duplicate, valueMap);

        for (IRBlock succ : duplicate.getSuccessors())
        {
            for (IRInstruction instr : succ.getInstructions())
            {
                for (Value oldVal : valueMap.keySet())
                {
                    if (instr.getOperands().contains(oldVal))
                    {
                        instr.replaceOperand(oldVal, valueMap.get(oldVal));
                    }
                }
            }
            if (succ.getTerminator() != null)
            {
                for (Value oldVal : valueMap.keySet())
                {
                    if (succ.getTerminator().getOperands().contains(oldVal))
                    {
                        succ.getTerminator().replaceOperand(oldVal, valueMap.get(oldVal));
                    }
                }
            }
        }

        method.removeBlock(duplicate);
    }

    private Map<Value, Value> buildValueMapping(IRBlock survivor, IRBlock duplicate)
    {
        Map<Value, Value> mapping = new HashMap<>();
        List<IRInstruction> survInstr = survivor.getInstructions();
        List<IRInstruction> dupInstr = duplicate.getInstructions();

        for (int i = 0; i < Math.min(survInstr.size(), dupInstr.size()); i++)
        {
            SSAValue survResult = survInstr.get(i).getResult();
            SSAValue dupResult = dupInstr.get(i).getResult();
            if (survResult != null && dupResult != null)
            {
                mapping.put(dupResult, survResult);
            }
        }
        return mapping;
    }

    private void updatePhisForMerge(IRBlock survivor, IRBlock duplicate, Map<Value, Value> valueMap)
    {
        for (IRBlock succ : survivor.getSuccessors())
        {
            for (IRInstruction instr : succ.getInstructions())
            {
                if (instr instanceof PhiInstruction)
                {
                    PhiInstruction phi = (PhiInstruction) instr;
                    Value dupValue = phi.getIncoming(duplicate);
                    if (dupValue != null)
                    {
                        Value mappedValue = valueMap.getOrDefault(dupValue, dupValue);
                        for (IRBlock pred : duplicate.getPredecessors())
                        {
                            phi.addIncoming(mappedValue, pred);
                        }
                        phi.removeIncoming(duplicate);
                    }
                }
            }
        }
    }
}
