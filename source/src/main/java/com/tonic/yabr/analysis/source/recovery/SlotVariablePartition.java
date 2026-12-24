package com.tonic.yabr.analysis.source.recovery;

import com.tonic.yabr.analysis.ssa.cfg.ExceptionHandler;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.BinaryOpInstruction;
import com.tonic.yabr.analysis.ssa.ir.CopyInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.LoadLocalInstruction;
import com.tonic.yabr.analysis.ssa.ir.PhiInstruction;
import com.tonic.yabr.analysis.ssa.ir.StoreLocalInstruction;
import com.tonic.yabr.analysis.ssa.ir.UnaryOpInstruction;
import com.tonic.yabr.analysis.ssa.value.SSAValue;
import com.tonic.yabr.analysis.ssa.value.Value;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Partitions each JVM local slot into one or more source variables using a reaching-definition analysis.
 */
public class SlotVariablePartition
{

    /**
     * Resolves the source name in scope for a {@code (slot, bytecode offset)}, or null when unknown.
     */
    @FunctionalInterface
    public interface ScopeNameResolver
    {
        /**
         * @param slot the JVM local slot
         * @param bytecodeOffset the offset the name must be in scope at
         * @return the declared name, or null when no name is in scope there
         */
        String nameAt(int slot, int bytecodeOffset);
    }

    private final IRMethod method;
    private final IntFunction<String> baseNameForSlot;
    private final ScopeNameResolver scopeNameResolver;
    private final ScopeNameResolver storeNameResolver;
    private final ScopeNameResolver scopeDescriptorResolver;

    private final Map<IRInstruction, String> instructionNames = new HashMap<>();

    /**
     * Partitions the method's slots immediately, using one resolver for both load and store offsets.
     *
     * @param method the method to analyze
     * @param baseNameForSlot supplies the fallback name for a slot with no scope name
     * @param scopeNameResolver resolves the declared name in scope at an offset, may be null
     */
    public SlotVariablePartition(IRMethod method, IntFunction<String> baseNameForSlot, ScopeNameResolver scopeNameResolver)
    {
        this(method, baseNameForSlot, scopeNameResolver, null);
    }

    /**
     * As the three-argument form, with a dedicated resolver for STORE offsets.
     *
     * @param method the method to analyze
     * @param baseNameForSlot supplies the fallback name for a slot with no scope name
     * @param scopeNameResolver resolves the declared name in scope at a load offset, may be null
     * @param storeNameResolver resolves the declared name in scope at a store offset, may be null
     */
    public SlotVariablePartition(IRMethod method, IntFunction<String> baseNameForSlot, ScopeNameResolver scopeNameResolver, ScopeNameResolver storeNameResolver)
    {
        this(method, baseNameForSlot, scopeNameResolver, storeNameResolver, null);
    }

    /**
     * As the four-argument form, with a resolver for the declared descriptor in scope, so two components
     * cannot share a debug name unless they share a type.
     *
     * @param method the method to analyze
     * @param baseNameForSlot supplies the fallback name for a slot with no scope name
     * @param scopeNameResolver resolves the declared name in scope at a load offset, may be null
     * @param storeNameResolver resolves the declared name in scope at a store offset, may be null
     * @param scopeDescriptorResolver resolves the declared descriptor in scope at an offset, may be null
     */
    public SlotVariablePartition(IRMethod method, IntFunction<String> baseNameForSlot, ScopeNameResolver scopeNameResolver, ScopeNameResolver storeNameResolver, ScopeNameResolver scopeDescriptorResolver)
    {
        this.method = method;
        this.baseNameForSlot = baseNameForSlot;
        this.scopeNameResolver = scopeNameResolver;
        this.storeNameResolver = storeNameResolver;
        this.scopeDescriptorResolver = scopeDescriptorResolver;
        compute();
    }

    /**
     * @param store the store whose target variable is wanted
     * @return the variable name, or null if the store was not analyzed
     */
    public String nameForStore(StoreLocalInstruction store)
    {
        return instructionNames.get(store);
    }

    /**
     * @param load the load whose source variable is wanted
     * @return the variable name, or null if the load was not analyzed
     */
    public String nameForLoad(LoadLocalInstruction load)
    {
        return instructionNames.get(load);
    }

    /**
     * @param phi the phi whose merged variable is wanted
     * @return the variable name, or null if the phi does not represent a local slot
     */
    public String nameForPhi(PhiInstruction phi)
    {
        return instructionNames.get(phi);
    }

    private static final class Node
    {
        final int id;
        final int slot;
        int parent;
        Node(int id, int slot)
        {
            this.id = id;
            this.slot = slot;
            this.parent = id;
        }
    }

    private final List<Node> nodes = new ArrayList<>();
    private final Map<IRInstruction, Node> defNode = new HashMap<>();

    private int find(int x)
    {
        int root = x;
        while (nodes.get(root).parent != root)
        {
            root = nodes.get(root).parent;
        }
        while (nodes.get(x).parent != x)
        {
            int next = nodes.get(x).parent;
            nodes.get(x).parent = root;
            x = next;
        }
        return root;
    }

    private void union(int a, int b)
    {
        int ra = find(a);
        int rb = find(b);
        if (ra == rb)
        {
            return;
        }
        if (ra < rb)
        {
            nodes.get(rb).parent = ra;
        }
        else
        {
            nodes.get(ra).parent = rb;
        }
    }

    private Node newNode(int slot)
    {
        Node n = new Node(nodes.size(), slot);
        nodes.add(n);
        return n;
    }

    private void compute()
    {
        int paramSlots = new MethodLocals(method).parameterSlotCount();
        Map<Integer, Node> paramEntryDef = new HashMap<>();
        for (int slot = 0; slot < paramSlots; slot++)
        {
            paramEntryDef.put(slot, newNode(slot));
        }

        Map<IRBlock, Map<Integer, Set<Node>>> blockIn = new HashMap<>();
        Map<IRBlock, Map<Integer, Set<Node>>> blockOut = new HashMap<>();
        List<IRBlock> blocks = method.getBlocks();
        for (IRBlock block : blocks)
        {
            blockIn.put(block, new HashMap<>());
            blockOut.put(block, new HashMap<>());
        }

        // Only stores (and parameter entry) define a slot. Phis are NOT treated as defs:
        // they are transparent merge points (see the final pass). Genuine control-flow
        // merges are recovered by the loads that read the merged value, so the stores that
        // feed a phi are unioned only when something actually reads them together.
        Map<IRBlock, List<SlotDef>> blockDefs = new HashMap<>();
        for (IRBlock block : blocks)
        {
            List<SlotDef> defs = new ArrayList<>();
            for (IRInstruction instr : block.getInstructions())
            {
                if (instr instanceof StoreLocalInstruction)
                {
                    int slot = ((StoreLocalInstruction) instr).getLocalIndex();
                    Node node = newNode(slot);
                    defNode.put(instr, node);
                    defs.add(new SlotDef(slot, node));
                }
            }
            blockDefs.put(block, defs);
        }

        IRBlock entry = blocks.isEmpty() ? null : blocks.get(0);
        if (entry != null)
        {
            Map<Integer, Set<Node>> entryIn = blockIn.get(entry);
            for (Map.Entry<Integer, Node> e : paramEntryDef.entrySet())
            {
                Set<Node> set = new HashSet<>();
                set.add(e.getValue());
                entryIn.put(e.getKey(), set);
            }
        }

        // Exception edges are not normal CFG edges, so handler blocks have no predecessors and would
        // otherwise receive no reaching definitions - fragmenting a slot that is really one variable
        // shared between the try body and the handler/finally (e.g. `num` in a try/catch/finally).
        // Build, per handler block, the set of try-region blocks it protects; an exception can be
        // thrown at any point in that region, so the handler's reaching-in includes every definition
        // reaching anywhere in the region (its blocks' IN plus their own stores).
        Map<IRBlock, Set<IRBlock>> protectedByHandler = new HashMap<>();
        List<ExceptionHandler> handlers = method.getExceptionHandlers();
        if (handlers != null)
        {
            for (ExceptionHandler h : handlers)
            {
                IRBlock hb = h.getHandlerBlock();
                if (hb == null || h.getTryStart() == null)
                {
                    continue;
                }
                int startOff = h.getTryStart().getBytecodeOffset();
                int endOff = h.getTryEnd() != null ? h.getTryEnd().getBytecodeOffset() : Integer.MAX_VALUE;
                Set<IRBlock> region = protectedByHandler.computeIfAbsent(hb, k -> new HashSet<>());
                for (IRBlock b : blocks)
                {
                    int off = b.getBytecodeOffset();
                    if (off >= startOff && off < endOff)
                    {
                        region.add(b);
                    }
                }
            }
        }

        boolean changed = true;
        while (changed)
        {
            changed = false;
            for (IRBlock block : blocks)
            {
                Map<Integer, Set<Node>> in = new HashMap<>();
                if (block == entry)
                {
                    mergeInto(in, blockIn.get(entry));
                }
                for (IRBlock pred : block.getPredecessors())
                {
                    // A predecessor may be absent from blockOut if a CFG transform left a dangling
                    // predecessor edge to a block no longer in method.getBlocks(); skip it.
                    Map<Integer, Set<Node>> predOut = blockOut.get(pred);
                    if (predOut != null)
                    {
                        mergeInto(in, predOut);
                    }
                }
                Set<IRBlock> protectedRegion = protectedByHandler.get(block);
                if (protectedRegion != null)
                {
                    for (IRBlock b : protectedRegion)
                    {
                        Map<Integer, Set<Node>> bIn = blockIn.get(b);
                        if (bIn != null)
                        {
                            mergeInto(in, bIn);
                        }
                        for (SlotDef d : blockDefs.get(b))
                        {
                            in.computeIfAbsent(d.slot, k -> new HashSet<>()).add(d.node);
                        }
                    }
                }
                Map<Integer, Set<Node>> out = transfer(in, blockDefs.get(block));
                if (!out.equals(blockOut.get(block)))
                {
                    blockOut.put(block, out);
                    changed = true;
                }
                blockIn.put(block, in);
            }
        }

        for (IRBlock block : blocks)
        {
            Map<Integer, Set<Node>> reaching = deepCopy(blockIn.getOrDefault(block, new HashMap<>()));
            // Phis sit at block entry and are transparent: record the value(s) reaching the
            // merge so the phi result can be named, but neither union nor redefine the slot.
            for (PhiInstruction phi : block.getPhiInstructions())
            {
                int slot = localSlotOfPhi(phi);
                if (slot < 0)
                {
                    continue;
                }
                // If the phi result is stored back to a slot, the phi IS that store's variable;
                // name it to match the store so the SSA-destruction copies that materialize the
                // phi agree with the store target instead of a (possibly unrelated) reaching value.
                Node storeNode = storeDefForPhiResult(phi);
                if (storeNode != null)
                {
                    phiRepresentative.put(phi, storeNode.id);
                    continue;
                }
                int rep = minId(reaching.get(slot));
                if (rep >= 0)
                {
                    phiRepresentative.put(phi, rep);
                }
            }
            for (IRInstruction instr : block.getInstructions())
            {
                if (instr instanceof LoadLocalInstruction)
                {
                    int slot = ((LoadLocalInstruction) instr).getLocalIndex();
                    Set<Node> defs = reaching.get(slot);
                    if (defs != null && !defs.isEmpty())
                    {
                        int rep = minId(defs);
                        for (Node d : defs)
                        {
                            union(rep, d.id);
                        }
                        loadReaching.put((LoadLocalInstruction) instr, rep);
                    }
                }
                else if (instr instanceof StoreLocalInstruction)
                {
                    StoreLocalInstruction store = (StoreLocalInstruction) instr;
                    int slot = store.getLocalIndex();
                    Node node = defNode.get(instr);
                    // Read-modify-write: when the stored value reads the same slot (e.g. `x = x + 2`,
                    // `x++`), this store continues the same source variable, not a new one. Union it
                    // with the definitions reaching the read so the def-use webs (the value being read
                    // vs. the value being written) collapse into one variable instead of fragmenting.
                    Set<Node> priorDefs = reaching.get(slot);
                    if (priorDefs != null && !priorDefs.isEmpty() && storeValueReadsSlot(store, slot))
                    {
                        int rep = minId(priorDefs);
                        union(rep, node.id);
                        for (Node d : priorDefs)
                        {
                            union(rep, d.id);
                        }
                    }
                    Set<Node> set = new HashSet<>();
                    set.add(node);
                    reaching.put(slot, set);
                }
            }
        }

        assignNames();
    }

    /**
     * True if the value stored by {@code store} transitively reads a load of the same slot (read-modify-write).
     */
    private boolean storeValueReadsSlot(StoreLocalInstruction store, int slot)
    {
        return valueReadsSlot(store.getValue(), slot, new HashSet<>());
    }

    private boolean valueReadsSlot(Value v, int slot, Set<SSAValue> seen)
    {
        if (!(v instanceof SSAValue))
        {
            return false;
        }
        SSAValue ssa = (SSAValue) v;
        if (!seen.add(ssa))
        {
            return false;
        }
        IRInstruction def = ssa.getDefinition();
        if (def == null)
        {
            return false;
        }
        if (def instanceof LoadLocalInstruction)
        {
            return ((LoadLocalInstruction) def).getLocalIndex() == slot;
        }
        // Trace through pure value-producing instructions (arithmetic, conversions, copies); stop at
        // stores/calls/field/array ops, which would make this a genuinely new value rather than an
        // in-place update of the slot.
        if (def instanceof BinaryOpInstruction || def instanceof UnaryOpInstruction || def instanceof CopyInstruction)
        {
            for (Value operand : def.getOperands())
            {
                if (valueReadsSlot(operand, slot, seen))
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether the value stored by {@code store} transitively depends on the slot's own variable - either a load of
     * the slot, or (following pure ops and phi merges) any SSA value that some OTHER store writes into the same
     * slot.
     */
    private boolean storedValueDependsOnSlot(StoreLocalInstruction store, int slot)
    {
        Set<SSAValue> storedToSlot = new HashSet<>();
        for (IRInstruction instr : defNode.keySet())
        {
            if (instr == store || !(instr instanceof StoreLocalInstruction))
            {
                continue;
            }
            StoreLocalInstruction s = (StoreLocalInstruction) instr;
            if (s.getLocalIndex() == slot && s.getValue() instanceof SSAValue)
            {
                storedToSlot.add((SSAValue) s.getValue());
            }
        }
        return dependsOnSlot(store.getValue(), slot, storedToSlot, new HashSet<>());
    }

    private boolean dependsOnSlot(Value v, int slot, Set<SSAValue> storedToSlot, Set<SSAValue> seen)
    {
        if (!(v instanceof SSAValue))
        {
            return false;
        }
        SSAValue ssa = (SSAValue) v;
        if (!seen.add(ssa))
        {
            return false;
        }
        if (storedToSlot.contains(ssa))
        {
            return true;
        }
        IRInstruction def = ssa.getDefinition();
        if (def == null)
        {
            return false;
        }
        if (def instanceof LoadLocalInstruction)
        {
            return ((LoadLocalInstruction) def).getLocalIndex() == slot;
        }
        if (def instanceof BinaryOpInstruction || def instanceof UnaryOpInstruction
                || def instanceof CopyInstruction || def instanceof PhiInstruction)
        {
            for (Value operand : def.getOperands())
            {
                if (dependsOnSlot(operand, slot, storedToSlot, seen))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static int minId(Set<Node> defs)
    {
        if (defs == null || defs.isEmpty())
        {
            return -1;
        }
        int min = Integer.MAX_VALUE;
        for (Node d : defs)
        {
            if (d.id < min)
            {
                min = d.id;
            }
        }
        return min;
    }

    private final Map<LoadLocalInstruction, Integer> loadReaching = new HashMap<>();
    private final Map<PhiInstruction, Integer> phiRepresentative = new HashMap<>();

    private void assignNames()
    {
        Map<Integer, Map<Integer, Integer>> slotComponentOrder = new LinkedHashMap<>();
        Map<Integer, List<Integer>> slotRoots = new LinkedHashMap<>();
        for (Node node : nodes)
        {
            int root = find(node.id);
            List<Integer> roots = slotRoots.computeIfAbsent(node.slot, k -> new ArrayList<>());
            if (!roots.contains(root))
            {
                roots.add(root);
            }
        }
        for (Map.Entry<Integer, List<Integer>> e : slotRoots.entrySet())
        {
            int slot = e.getKey();
            List<Integer> roots = new ArrayList<>(e.getValue());
            roots.sort(Integer::compareTo);
            Map<Integer, Integer> order = new HashMap<>();
            for (int i = 0; i < roots.size(); i++)
            {
                order.put(roots.get(i), i);
            }
            slotComponentOrder.put(slot, order);
        }

        // Collect the bytecode offsets of each component's real instructions. Loads sit inside the
        // variable's LocalVariableTable scope, so they identify the right name when a slot is reused.
        Map<Integer, List<Integer>> rootOffsets = new HashMap<>();
        Set<Integer> storeOffsets = new HashSet<>();
        for (Map.Entry<IRInstruction, Node> e : defNode.entrySet())
        {
            addOffset(rootOffsets, find(e.getValue().id), e.getKey().getBytecodeOffset());
            if (e.getKey().getBytecodeOffset() >= 0)
            {
                storeOffsets.add(e.getKey().getBytecodeOffset());
            }
        }
        for (Map.Entry<LoadLocalInstruction, Integer> e : loadReaching.entrySet())
        {
            addOffset(rootOffsets, find(e.getValue()), e.getKey().getBytecodeOffset());
        }
        this.componentStoreOffsets = storeOffsets;

        // One name per component: the LVT name covering its offsets when available, else the slot-based
        // fallback (which keeps each split uniquely named when there is no debug info).
        Map<Integer, String> rootName = new HashMap<>();
        Set<Integer> scopedRoots = new HashSet<>();
        // Every debug name any slot's components can claim, collected up front: a fallback name must not
        // collide with a debug name on a DIFFERENT slot either. A prior generation's fallback (`local4_1`)
        // becomes a declared name on whatever slot relowering assigns, so a later generation synthesizing
        // the same pattern for slot 4 would merge two unrelated variables - and their types with them.
        Set<String> reservedDebugNames = new HashSet<>();
        for (Map.Entry<Integer, Map<Integer, Integer>> se : slotComponentOrder.entrySet())
        {
            for (int root : se.getValue().keySet())
            {
                String scoped = scopeName(se.getKey(), rootOffsets.get(root));
                if (scoped != null)
                {
                    reservedDebugNames.add(scoped);
                }
            }
        }
        // A debug name identifies one variable only together with its TYPE. javac reuses a slot for two
        // differently-typed variables, and reuses a source name across disjoint scopes on DIFFERENT slots;
        // either way the components are separate variables. Letting them share a name merges them into one
        // declaration that carries only one of the types, so the other's assignments and reads no longer
        // compile. The first claimant of a name keeps it; a claimant with another type takes a fallback.
        Map<String, String> claimedDebugTypes = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, Integer>> se : slotComponentOrder.entrySet())
        {
            int slot = se.getKey();
            Map<Integer, Integer> order = se.getValue();
            // Pass 1: LVT-scoped names are authoritative - a component whose offsets fall inside a debug
            // variable's scope owns that name. Claim these first so reused-slot components cannot steal them.
            //
            // A single debug variable can legitimately fan out into several same-named components (a variable
            // fragmented by exception edges into try/finally copies, or reassigned in place). Those must all keep
            // the name so they stay one variable. But the recompiler also spills an inlined sub-expression into a
            // free named local's slot inside that name's scope; that spill is a DIFFERENT value and must NOT
            // inherit the name, or it materializes as a spurious assignment to the named variable instead of
            // inlining back into its single use. Distinguish the two: a spill temp is single-def, single-use, and
            // its stored value does not read its own slot back (a real reassignment like `n = n + 2` does; an
            // independent `t = f(...)` does not). Such a component is left for Pass 2 to give a fresh fallback name.
            Set<String> used = new HashSet<>();
            Map<String, List<Integer>> componentsByName = new LinkedHashMap<>();
            Map<Integer, String> rootDescriptor = new HashMap<>();
            for (int root : order.keySet())
            {
                String scoped = scopeName(slot, rootOffsets.get(root));
                if (scoped == null)
                {
                    continue;
                }
                componentsByName.computeIfAbsent(scoped, k -> new ArrayList<>()).add(root);
                String descriptor = scopeDescriptor(slot, rootOffsets.get(root));
                if (descriptor != null)
                {
                    rootDescriptor.put(root, descriptor);
                }
            }
            for (Map.Entry<String, List<Integer>> ce : componentsByName.entrySet())
            {
                String name = ce.getKey();
                // Split the name's components by declared type, keeping the first type as the owner of the
                // name. A component whose type is UNKNOWN stays with the owner - only a known, different type
                // proves a separate variable, and treating an unresolved lookup as a mismatch would strand a
                // plain variable on a fallback name whenever one generation's table is thinner.
                String owner = claimedDebugTypes.get(name);
                List<Integer> roots = new ArrayList<>();
                for (int root : ce.getValue())
                {
                    String descriptor = rootDescriptor.get(root);
                    if (owner == null && descriptor != null)
                    {
                        owner = descriptor;
                    }
                    if (descriptor == null || owner.equals(descriptor))
                    {
                        roots.add(root);
                    }
                }
                if (roots.isEmpty())
                {
                    continue;
                }
                boolean claimed = false;
                for (int root : roots)
                {
                    if (roots.size() > 1 && isReusedSlotSpillTemp(root, slot, roots, rootOffsets))
                    {
                        continue;
                    }
                    rootName.put(root, name);
                    scopedRoots.add(root);
                    used.add(name);
                    claimed = true;
                }
                if (claimed && owner != null)
                {
                    claimedDebugTypes.put(name, owner);
                }
            }
            // Pass 2: remaining components get a fallback name that does NOT collide with a scoped name. The
            // base (slot) name is the LVT variable's name; a component living outside that variable's scope
            // (e.g. a return-value temp reusing the slot) must not reuse it, else the two merge and the slot's
            // type widens to Object.
            for (Map.Entry<Integer, Integer> ce : order.entrySet())
            {
                int root = ce.getKey();
                if (rootName.containsKey(root))
                {
                    continue;
                }
                int idx = ce.getValue();
                String name = nameFor(slot, idx);
                while (used.contains(name) || reservedDebugNames.contains(name))
                {
                    name = "local" + slot + "_" + (++idx);
                }
                rootName.put(root, name);
                used.add(name);
            }
        }

        // Pass 3: a cross-slot spill copy adopts its source variable's name. javac spills a value into a
        // fresh un-named slot around an inlined finally (`iload src; istore spill; [copy]; iload spill`);
        // the spill component then falls back to a slot name while reads that resolve through the source
        // keep its debug name, splitting one source variable into two inconsistent names. When the spill's
        // single def is a bare load of another slot's debug-named, single-store variable - so the source
        // cannot change between the copy and its reads - the spill IS that variable: name it so, and the
        // spill assignment collapses as an identity store.
        Map<Integer, List<StoreLocalInstruction>> rootStores = new HashMap<>();
        for (Map.Entry<IRInstruction, Node> e : defNode.entrySet())
        {
            if (e.getKey() instanceof StoreLocalInstruction)
            {
                rootStores.computeIfAbsent(find(e.getValue().id), k -> new ArrayList<>())
                        .add((StoreLocalInstruction) e.getKey());
            }
        }
        for (Map.Entry<Integer, List<StoreLocalInstruction>> e : rootStores.entrySet())
        {
            int spillRoot = e.getKey();
            if (scopedRoots.contains(spillRoot) || e.getValue().size() != 1)
            {
                continue;
            }
            StoreLocalInstruction spill = e.getValue().get(0);
            if (!(spill.getValue() instanceof SSAValue))
            {
                continue;
            }
            Integer srcRoot = null;
            IRInstruction def = ((SSAValue) spill.getValue()).getDefinition();
            if (def instanceof LoadLocalInstruction
                    && ((LoadLocalInstruction) def).getLocalIndex() != spill.getLocalIndex())
            {
                Integer srcRep = loadReaching.get(def);
                if (srcRep != null)
                {
                    srcRoot = find(srcRep);
                }
            }
            else
            {
                // The lifter forwards a value stored and immediately reloaded, so the spill stores the SAME
                // SSA value as the source variable's own store, with no load in between.
                for (Map.Entry<Integer, List<StoreLocalInstruction>> se : rootStores.entrySet())
                {
                    if (se.getKey() == spillRoot || se.getValue().size() != 1)
                    {
                        continue;
                    }
                    StoreLocalInstruction src = se.getValue().get(0);
                    if (src.getValue() == spill.getValue() && src.getLocalIndex() != spill.getLocalIndex())
                    {
                        srcRoot = se.getKey();
                        break;
                    }
                }
            }
            if (srcRoot == null || !scopedRoots.contains(srcRoot))
            {
                continue;
            }
            List<StoreLocalInstruction> srcStores = rootStores.get(srcRoot);
            if (srcStores == null || srcStores.size() != 1)
            {
                continue;
            }
            rootName.put(spillRoot, rootName.get(srcRoot));
        }

        for (Map.Entry<IRInstruction, Node> e : defNode.entrySet())
        {
            instructionNames.put(e.getKey(), rootName.get(find(e.getValue().id)));
        }
        for (Map.Entry<LoadLocalInstruction, Integer> e : loadReaching.entrySet())
        {
            instructionNames.put(e.getKey(), rootName.get(find(e.getValue())));
        }
        for (Map.Entry<PhiInstruction, Integer> e : phiRepresentative.entrySet())
        {
            instructionNames.put(e.getKey(), rootName.get(find(e.getValue())));
        }
        String dbgSlot = System.getProperty("yabr.debug.slot");
        if (dbgSlot != null)
        {
            int want = Integer.parseInt(dbgSlot);
            for (Map.Entry<IRInstruction, Node> e : defNode.entrySet())
            {
                if (e.getValue().slot == want)
                {
                    System.err.println("[part] DEF off=" + e.getKey().getBytecodeOffset()
                            + " kind=" + e.getKey().getClass().getSimpleName()
                            + " root=" + find(e.getValue().id)
                            + " name=" + rootName.get(find(e.getValue().id))
                            + " rootOffs=" + rootOffsets.get(find(e.getValue().id)));
                }
            }
            for (Map.Entry<LoadLocalInstruction, Integer> e : loadReaching.entrySet())
            {
                if (e.getKey().getLocalIndex() == want)
                {
                    System.err.println("[part] LOAD off=" + e.getKey().getBytecodeOffset()
                            + " root=" + find(e.getValue())
                            + " name=" + rootName.get(find(e.getValue())));
                }
            }
        }
    }

    /**
     * Whether {@code root} is a recompiler spill of an inlined sub-expression that merely reuses another named
     * local's slot within that local's live range.
     */
    private boolean isReusedSlotSpillTemp(int root, int slot, List<Integer> sameNameRoots, Map<Integer, List<Integer>> rootOffsets)
    {
        int defs = 0;
        StoreLocalInstruction theStore = null;
        for (Map.Entry<IRInstruction, Node> e : defNode.entrySet())
        {
            if (find(e.getValue().id) != root)
            {
                continue;
            }
            defs++;
            if (e.getKey() instanceof StoreLocalInstruction)
            {
                theStore = (StoreLocalInstruction) e.getKey();
            }
        }
        if (defs != 1 || theStore == null)
        {
            return false;
        }
        int loads = 0;
        for (Integer v : loadReaching.values())
        {
            if (find(v) == root)
            {
                loads++;
            }
        }
        if (loads != 1)
        {
            return false;
        }
        if (storedValueDependsOnSlot(theStore, slot))
        {
            return false;
        }
        return isRangeNestedInSibling(root, sameNameRoots, rootOffsets);
    }

    /**
     * Whether {@code root}'s offset range is strictly contained within some other same-named component's range.
     */
    private boolean isRangeNestedInSibling(int root, List<Integer> sameNameRoots, Map<Integer, List<Integer>> rootOffsets)
    {
        List<Integer> mine = rootOffsets.get(root);
        if (mine == null || mine.isEmpty())
        {
            return false;
        }
        int myMin = Integer.MAX_VALUE;
        int myMax = Integer.MIN_VALUE;
        for (int o : mine)
        {
            myMin = Math.min(myMin, o);
            myMax = Math.max(myMax, o);
        }
        for (int other : sameNameRoots)
        {
            if (other == root)
            {
                continue;
            }
            List<Integer> os = rootOffsets.get(other);
            if (os == null || os.isEmpty())
            {
                continue;
            }
            int oMin = Integer.MAX_VALUE;
            int oMax = Integer.MIN_VALUE;
            for (int o : os)
            {
                oMin = Math.min(oMin, o);
                oMax = Math.max(oMax, o);
            }
            if (oMin <= myMin && myMax <= oMax && (oMin < myMin || myMax < oMax))
            {
                return true;
            }
        }
        return false;
    }

    private void addOffset(Map<Integer, List<Integer>> map, int root, int offset)
    {
        if (offset >= 0)
        {
            map.computeIfAbsent(root, k -> new ArrayList<>()).add(offset);
        }
    }

    /**
     * Store offsets across all components, so scopeName probes a store at the pc where it takes effect.
     */
    private Set<Integer> componentStoreOffsets = new HashSet<>();

    /**
     * The declared descriptor in scope over a component's offsets, by the same majority vote scopeName uses.
     */
    private String scopeDescriptor(int slot, List<Integer> offsets)
    {
        if (scopeDescriptorResolver == null || offsets == null || offsets.isEmpty())
        {
            return null;
        }
        Map<String, Integer> votes = new HashMap<>();
        for (int off : offsets)
        {
            String d = scopeDescriptorResolver.nameAt(slot, off);
            if (d != null)
            {
                votes.merge(d, 1, Integer::sum);
            }
        }
        String best = null;
        int bestCount = 0;
        for (Map.Entry<String, Integer> e : votes.entrySet())
        {
            if (e.getValue() > bestCount)
            {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }

    private String scopeName(int slot, List<Integer> offsets)
    {
        if (scopeNameResolver == null || offsets == null || offsets.isEmpty())
        {
            return null;
        }
        Map<String, Integer> votes = new HashMap<>();
        for (int off : offsets)
        {
            // A load sits inside its variable's scope; a store sits just BEFORE it (the slot becomes
            // live at the next instruction), so the store resolver probes the exact following pc.
            String n = componentStoreOffsets.contains(off) && storeNameResolver != null
                    ? storeNameResolver.nameAt(slot, off)
                    : scopeNameResolver.nameAt(slot, off);
            if (n != null)
            {
                votes.merge(n, 1, Integer::sum);
            }
        }
        String best = null;
        int bestCount = 0;
        for (Map.Entry<String, Integer> e : votes.entrySet())
        {
            if (e.getValue() > bestCount)
            {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }

    private String nameFor(int slot, int componentIndex)
    {
        if (componentIndex == 0)
        {
            return baseNameForSlot.apply(slot);
        }
        return "local" + slot + "_" + componentIndex;
    }

    private Map<Integer, Set<Node>> transfer(Map<Integer, Set<Node>> in, List<SlotDef> defs)
    {
        Map<Integer, Set<Node>> out = deepCopy(in);
        for (SlotDef def : defs)
        {
            Set<Node> set = new HashSet<>();
            set.add(def.node);
            out.put(def.slot, set);
        }
        return out;
    }

    private void mergeInto(Map<Integer, Set<Node>> target, Map<Integer, Set<Node>> source)
    {
        for (Map.Entry<Integer, Set<Node>> e : source.entrySet())
        {
            target.computeIfAbsent(e.getKey(), k -> new HashSet<>()).addAll(e.getValue());
        }
    }

    private Map<Integer, Set<Node>> deepCopy(Map<Integer, Set<Node>> source)
    {
        Map<Integer, Set<Node>> copy = new HashMap<>();
        for (Map.Entry<Integer, Set<Node>> e : source.entrySet())
        {
            copy.put(e.getKey(), new HashSet<>(e.getValue()));
        }
        return copy;
    }

    private static final class SlotDef
    {
        final int slot;
        final Node node;
        SlotDef(int slot, Node node)
        {
            this.slot = slot;
            this.node = node;
        }
    }

    /**
     * The store def-node for a slot that the phi's result is stored into, or null.
     */
    private Node storeDefForPhiResult(PhiInstruction phi)
    {
        SSAValue result = phi.getResult();
        if (result == null)
        {
            return null;
        }
        int homeSlot = slotFromPhiResultName(phi);
        for (IRInstruction use : result.getUses())
        {
            if (use instanceof StoreLocalInstruction)
            {
                // Skip cross-slot copies of the phi result (e.g. `x = i`, where i is this loop
                // phi): the phi belongs to its own slot, not a slot that merely copies its value.
                // Such a store would otherwise make the phi adopt the copy target's web.
                if (homeSlot >= 0 && ((StoreLocalInstruction) use).getLocalIndex() != homeSlot)
                {
                    continue;
                }
                Node node = defNode.get(use);
                if (node != null)
                {
                    return node;
                }
            }
        }
        return null;
    }

    private int localSlotOfPhi(PhiInstruction phi)
    {
        SSAValue result = phi.getResult();
        if (result == null)
        {
            return -1;
        }
        int homeSlot = slotFromPhiResultName(phi);
        for (IRInstruction use : result.getUses())
        {
            if (use instanceof StoreLocalInstruction)
            {
                int slot = ((StoreLocalInstruction) use).getLocalIndex();
                if (homeSlot >= 0 && slot != homeSlot)
                {
                    continue;
                }
                return slot;
            }
        }
        return homeSlot;
    }

    /**
     * The local slot a phi result belongs to, derived from its SSA name.
     */
    private int slotFromPhiResultName(PhiInstruction phi)
    {
        SSAValue result = phi.getResult();
        if (result == null)
        {
            return -1;
        }
        String name = result.getName();
        if (name == null)
        {
            return -1;
        }
        if (name.startsWith("phi_"))
        {
            try
            {
                return Integer.parseInt(name.substring(4));
            }
            catch (NumberFormatException ignored)
            {
            }
        }
        if (name.matches("v\\d+(_\\d+)?"))
        {
            int underscore = name.indexOf('_');
            String digits = underscore >= 0 ? name.substring(1, underscore) : name.substring(1);
            try
            {
                return Integer.parseInt(digits);
            }
            catch (NumberFormatException ignored)
            {
            }
        }
        return -1;
    }

}
