package com.tonic.yabr.analysis.instrumentation.transform;

import com.tonic.yabr.analysis.instrumentation.InstrumentationConfig;
import com.tonic.yabr.analysis.instrumentation.InstrumentationTarget;
import com.tonic.yabr.analysis.instrumentation.factory.InstrumentationFactory;
import com.tonic.yabr.analysis.instrumentation.filter.InstrumentationFilter;
import com.tonic.yabr.analysis.instrumentation.hook.*;
import com.tonic.yabr.analysis.ssa.cfg.ExceptionHandler;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.*;
import com.tonic.yabr.analysis.ssa.type.ArrayType;
import com.tonic.yabr.analysis.ssa.value.SSAValue;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.Modifiers;

import java.lang.reflect.Modifier;
import java.util.*;

/**
 * Transform that applies instrumentation hooks to IR methods.
 */
public class InstrumentationTransform
{

    private final List<Hook> hooks;
    private final InstrumentationConfig config;
    private final InstrumentationFactory factory;

    private int lastInstrumentationCount;

    /**
     * Creates a transform that applies the given hooks under the given configuration.
     * @param hooks the hooks to apply
     * @param config the instrumentation configuration
     */
    public InstrumentationTransform(List<Hook> hooks, InstrumentationConfig config)
    {
        this.hooks = hooks;
        this.config = config;
        this.factory = new InstrumentationFactory();
    }

    /**
     * @return the last instrumentation count
     */
    public int getLastInstrumentationCount()
    {
        return lastInstrumentationCount;
    }

    /**
     * Instruments a single method.
     * @param irMethod the IR method to instrument
     * @param sourceMethod the source method entry
     * @param classFile the class file
     * @return number of instrumentation points applied
     */
    public int instrumentMethod(IRMethod irMethod, MethodEntry sourceMethod, ClassFile classFile)
    {
        if (!shouldInstrumentMethod(sourceMethod))
        {
            return 0;
        }

        lastInstrumentationCount = 0;
        String className = classFile.getClassName();

        // Sort hooks by priority (lower = first)
        List<Hook> sortedHooks = new ArrayList<>(hooks);
        sortedHooks.sort(Comparator.comparingInt(Hook::getPriority));

        for (Hook hook : sortedHooks)
        {
            if (!hook.isEnabled()) continue;
            if (!matchesFilters(hook.getFilters(), classFile, sourceMethod)) continue;

            try
            {
                switch (hook.getTarget())
                {
                    case METHOD_ENTRY:
                        lastInstrumentationCount += instrumentMethodEntry(irMethod, (MethodEntryHook) hook, sourceMethod, className);
                        break;
                    case METHOD_EXIT:
                        lastInstrumentationCount += instrumentMethodExit(irMethod, (MethodExitHook) hook, sourceMethod, className);
                        break;
                    case FIELD_WRITE:
                        lastInstrumentationCount += instrumentFieldWrites(irMethod, (FieldWriteHook) hook);
                        break;
                    case FIELD_READ:
                        lastInstrumentationCount += instrumentFieldReads(irMethod, (FieldReadHook) hook);
                        break;
                    case ARRAY_STORE:
                        lastInstrumentationCount += instrumentArrayStores(irMethod, (ArrayStoreHook) hook);
                        break;
                    case ARRAY_LOAD:
                        lastInstrumentationCount += instrumentArrayLoads(irMethod, (ArrayLoadHook) hook);
                        break;
                    case METHOD_CALL_BEFORE:
                    case METHOD_CALL_AFTER:
                        lastInstrumentationCount += instrumentMethodCalls(irMethod, (MethodCallHook) hook);
                        break;
                    case EXCEPTION_HANDLER:
                        lastInstrumentationCount += instrumentExceptionHandlers(irMethod, (ExceptionHook) hook, className);
                        break;
                }
            }
            catch (Exception e)
            {
                if (config.isFailOnError())
                {
                    throw new RuntimeException("Failed to apply hook " + hook.getTarget() +
                            " to method " + sourceMethod.getName(), e);
                }
                if (config.isVerbose())
                {
                    System.err.println("Warning: Failed to apply hook to " + sourceMethod.getName() + ": " + e.getMessage());
                }
            }
        }

        return lastInstrumentationCount;
    }

    private boolean shouldInstrumentMethod(MethodEntry method)
    {
        int access = method.getAccess();

        if (config.isSkipAbstract() && Modifier.isAbstract(access)) return false;
        if (config.isSkipNative() && Modifier.isNative(access)) return false;
        if (config.isSkipSynthetic() && (access & Modifiers.SYNTHETIC) != 0) return false;
        if (config.isSkipBridge() && (access & Modifiers.BRIDGE) != 0) return false;
        if (config.isSkipConstructors() && method.getName().equals("<init>")) return false;
        if (config.isSkipStaticInitializers() && method.getName().equals("<clinit>")) return false;

        return method.getCodeAttribute() != null;
    }

    private boolean matchesFilters(List<InstrumentationFilter> filters, ClassFile classFile, MethodEntry method)
    {
        for (InstrumentationFilter filter : filters)
        {
            if (!filter.matchesClass(classFile)) return false;
            if (!filter.matchesMethod(method)) return false;
        }
        return true;
    }

    private int instrumentMethodEntry(IRMethod irMethod, MethodEntryHook hook, MethodEntry sourceMethod, String className)
    {
        IRBlock entryBlock = irMethod.getEntryBlock();
        if (entryBlock == null) return 0;

        List<IRInstruction> hookInstructions = factory.createMethodEntryHook(hook, irMethod, sourceMethod, className);

        // Insert at the beginning of entry block (after phi instructions would go)
        for (int i = 0; i < hookInstructions.size(); i++)
        {
            entryBlock.insertInstruction(i, hookInstructions.get(i));
        }

        return 1;
    }

    private int instrumentMethodExit(IRMethod irMethod, MethodExitHook hook, MethodEntry sourceMethod, String className)
    {
        int count = 0;

        for (IRBlock block : irMethod.getBlocks())
        {
            List<IRInstruction> instructions = block.getInstructions();
            if (instructions.isEmpty()) continue;

            IRInstruction last = instructions.get(instructions.size() - 1);
            if (last instanceof ReturnInstruction)
            {
                ReturnInstruction ret = (ReturnInstruction) last;

                List<IRInstruction> hookInstructions = factory.createMethodExitHook(
                        hook, irMethod, ret, sourceMethod, className);

                int insertIdx = instructions.size() - 1;
                for (int i = 0; i < hookInstructions.size(); i++)
                {
                    block.insertInstruction(insertIdx + i, hookInstructions.get(i));
                }

                count++;
            }
        }

        return count;
    }

    private int instrumentFieldWrites(IRMethod irMethod, FieldWriteHook hook)
    {
        int count = 0;

        for (IRBlock block : irMethod.getBlocks())
        {
            List<IRInstruction> instructions = new ArrayList<>(block.getInstructions());
            int offset = 0;

            for (int i = 0; i < instructions.size(); i++)
            {
                IRInstruction instr = instructions.get(i);

                if (instr instanceof FieldAccessInstruction)
                {
                    FieldAccessInstruction fieldAccess = (FieldAccessInstruction) instr;
                    if (!fieldAccess.isStore()) continue;

                    if (!matchesFieldFilters(hook.getFilters(), fieldAccess)) continue;
                    if (fieldAccess.isStatic() && !hook.isInstrumentStatic()) continue;
                    if (!fieldAccess.isStatic() && !hook.isInstrumentInstance()) continue;

                    List<IRInstruction> hookInstructions = factory.createFieldWriteHook(hook, fieldAccess);

                    int insertIdx = i + offset;
                    for (int j = 0; j < hookInstructions.size(); j++)
                    {
                        block.insertInstruction(insertIdx + j, hookInstructions.get(j));
                    }
                    offset += hookInstructions.size();

                    if (hook.isCanModifyValue() && !hookInstructions.isEmpty())
                    {
                        IRInstruction lastHook = hookInstructions.get(hookInstructions.size() - 1);
                        if (lastHook instanceof InvokeInstruction)
                        {
                            InvokeInstruction hookInvoke = (InvokeInstruction) lastHook;
                            if (hookInvoke.getResult() != null)
                            {
                                fieldAccess.replaceOperand(fieldAccess.getValue(), hookInvoke.getResult());
                            }
                        }
                    }

                    count++;
                }
            }
        }

        return count;
    }

    private int instrumentFieldReads(IRMethod irMethod, FieldReadHook hook)
    {
        int count = 0;

        for (IRBlock block : irMethod.getBlocks())
        {
            List<IRInstruction> instructions = new ArrayList<>(block.getInstructions());
            int offset = 0;

            for (int i = 0; i < instructions.size(); i++)
            {
                IRInstruction instr = instructions.get(i);

                if (instr instanceof FieldAccessInstruction)
                {
                    FieldAccessInstruction fieldAccess = (FieldAccessInstruction) instr;
                    if (!fieldAccess.isLoad()) continue;

                    if (!matchesFieldFilters(hook.getFilters(), fieldAccess)) continue;
                    if (fieldAccess.isStatic() && !hook.isInstrumentStatic()) continue;
                    if (!fieldAccess.isStatic() && !hook.isInstrumentInstance()) continue;

                    List<IRInstruction> hookInstructions = factory.createFieldReadHook(hook, fieldAccess);

                    int insertIdx = i + offset + 1;
                    for (int j = 0; j < hookInstructions.size(); j++)
                    {
                        block.insertInstruction(insertIdx + j, hookInstructions.get(j));
                    }
                    offset += hookInstructions.size();

                    count++;
                }
            }
        }

        return count;
    }

    private int instrumentArrayStores(IRMethod irMethod, ArrayStoreHook hook)
    {
        int count = 0;

        for (IRBlock block : irMethod.getBlocks())
        {
            List<IRInstruction> instructions = new ArrayList<>(block.getInstructions());
            int offset = 0;

            for (int i = 0; i < instructions.size(); i++)
            {
                IRInstruction instr = instructions.get(i);

                if (instr instanceof ArrayAccessInstruction)
                {
                    ArrayAccessInstruction arrayAccess = (ArrayAccessInstruction) instr;
                    if (!arrayAccess.isStore()) continue;

                    String typeFilter = hook.getArrayTypeFilter();
                    if (typeFilter != null && arrayAccess.getArray() != null)
                    {
                        var arrayType = arrayAccess.getArray().getType();
                        // Skip only when the array's element type is known and does not match the
                        // filter; an imprecise type is instrumented rather than silently dropped.
                        if (arrayType instanceof ArrayType && !typeFilter.equals(arrayType.getDescriptor()))
                        {
                            continue;
                        }
                    }

                    List<IRInstruction> hookInstructions = factory.createArrayStoreHook(hook, arrayAccess);

                    int insertIdx = i + offset;
                    for (int j = 0; j < hookInstructions.size(); j++)
                    {
                        block.insertInstruction(insertIdx + j, hookInstructions.get(j));
                    }
                    offset += hookInstructions.size();

                    if (hook.isCanModifyValue() && !hookInstructions.isEmpty())
                    {
                        IRInstruction lastHook = hookInstructions.get(hookInstructions.size() - 1);
                        if (lastHook instanceof InvokeInstruction)
                        {
                            InvokeInstruction hookInvoke = (InvokeInstruction) lastHook;
                            if (hookInvoke.getResult() != null)
                            {
                                arrayAccess.replaceOperand(arrayAccess.getValue(), hookInvoke.getResult());
                            }
                        }
                    }

                    count++;
                }
            }
        }

        return count;
    }

    private int instrumentArrayLoads(IRMethod irMethod, ArrayLoadHook hook)
    {
        int count = 0;

        for (IRBlock block : irMethod.getBlocks())
        {
            List<IRInstruction> instructions = new ArrayList<>(block.getInstructions());
            int offset = 0;

            for (int i = 0; i < instructions.size(); i++)
            {
                IRInstruction instr = instructions.get(i);

                if (instr instanceof ArrayAccessInstruction)
                {
                    ArrayAccessInstruction arrayAccess = (ArrayAccessInstruction) instr;
                    if (!arrayAccess.isLoad()) continue;

                    List<IRInstruction> hookInstructions = factory.createArrayLoadHook(hook, arrayAccess);

                    int insertIdx = i + offset + 1;
                    for (int j = 0; j < hookInstructions.size(); j++)
                    {
                        block.insertInstruction(insertIdx + j, hookInstructions.get(j));
                    }
                    offset += hookInstructions.size();

                    count++;
                }
            }
        }

        return count;
    }

    private int instrumentMethodCalls(IRMethod irMethod, MethodCallHook hook)
    {
        int count = 0;

        for (IRBlock block : irMethod.getBlocks())
        {
            List<IRInstruction> instructions = new ArrayList<>(block.getInstructions());
            int offset = 0;

            for (int i = 0; i < instructions.size(); i++)
            {
                IRInstruction instr = instructions.get(i);

                if (instr instanceof InvokeInstruction)
                {
                    InvokeInstruction invoke = (InvokeInstruction) instr;

                    if (!matchesCallTarget(hook, invoke)) continue;

                    boolean isBefore = hook.getTarget() == InstrumentationTarget.METHOD_CALL_BEFORE;
                    List<IRInstruction> hookInstructions = factory.createMethodCallHook(hook, invoke, isBefore);

                    if (isBefore)
                    {
                        int insertIdx = i + offset;
                        for (int j = 0; j < hookInstructions.size(); j++)
                        {
                            block.insertInstruction(insertIdx + j, hookInstructions.get(j));
                        }
                    }
                    else
                    {
                        int insertIdx = i + offset + 1;
                        for (int j = 0; j < hookInstructions.size(); j++)
                        {
                            block.insertInstruction(insertIdx + j, hookInstructions.get(j));
                        }
                    }
                    offset += hookInstructions.size();

                    count++;
                }
            }
        }

        return count;
    }

    private int instrumentExceptionHandlers(IRMethod irMethod, ExceptionHook hook, String className)
    {
        int count = 0;

        for (ExceptionHandler handler : irMethod.getExceptionHandlers())
        {
            IRBlock handlerBlock = handler.getHandlerBlock();
            if (handlerBlock == null) continue;

            SSAValue exceptionValue = irMethod.getHandlerExceptionValue(handlerBlock);
            if (exceptionValue == null) continue;

            List<IRInstruction> hookInstructions = factory.createExceptionHook(
                    hook, exceptionValue, className, irMethod.getName());

            // Insert at the handler entry, after any phi instructions, where the caught exception is live.
            int insertIdx = handlerBlock.getPhiInstructions().size();
            for (int i = 0; i < hookInstructions.size(); i++)
            {
                handlerBlock.insertInstruction(insertIdx + i, hookInstructions.get(i));
            }

            count++;
        }

        return count;
    }

    private boolean matchesFieldFilters(List<InstrumentationFilter> filters, FieldAccessInstruction fieldAccess)
    {
        for (InstrumentationFilter filter : filters)
        {
            if (!filter.matchesField(fieldAccess.getOwner(), fieldAccess.getName(), fieldAccess.getDescriptor()))
            {
                return false;
            }
        }
        return true;
    }

    private boolean matchesCallTarget(MethodCallHook hook, InvokeInstruction invoke)
    {
        if (hook.getTargetClass() != null && !hook.getTargetClass().equals(invoke.getOwner()))
        {
            return false;
        }
        if (hook.getTargetMethod() != null && !hook.getTargetMethod().equals(invoke.getName()))
        {
            return false;
        }
        return hook.getTargetDescriptor() == null || hook.getTargetDescriptor().equals(invoke.getDescriptor());
    }
}
