package com.tonic.yabr.analysis.execution.core;

import com.tonic.yabr.analysis.execution.dispatch.ConstantDynamicInfo;
import com.tonic.yabr.analysis.execution.dispatch.DispatchContext;
import com.tonic.yabr.analysis.execution.dispatch.FieldInfo;
import com.tonic.yabr.analysis.execution.dispatch.InvokeDynamicInfo;
import com.tonic.yabr.analysis.execution.dispatch.MethodHandleInfo;
import com.tonic.yabr.analysis.execution.dispatch.MethodInfo;
import com.tonic.yabr.analysis.execution.dispatch.MethodTypeInfo;
import com.tonic.yabr.analysis.execution.dispatch.OpcodeDispatcher.DispatchResult;
import com.tonic.yabr.analysis.execution.dispatch.OpcodeDispatcher;
import com.tonic.yabr.analysis.execution.frame.CallStack;
import com.tonic.yabr.analysis.execution.frame.StackFrame;
import com.tonic.yabr.analysis.execution.heap.ArrayInstance;
import com.tonic.yabr.analysis.execution.heap.HeapManager;
import com.tonic.yabr.analysis.execution.heap.ObjectInstance;
import com.tonic.yabr.analysis.execution.invoke.InvocationContext;
import com.tonic.yabr.analysis.execution.invoke.InvocationHandler;
import com.tonic.yabr.analysis.execution.invoke.InvocationResult;
import com.tonic.yabr.analysis.execution.invoke.NativeContext;
import com.tonic.yabr.analysis.execution.invoke.NativeException;
import com.tonic.yabr.analysis.execution.invoke.NativeRegistry;
import com.tonic.yabr.analysis.execution.invoke.RecursiveHandler;
import com.tonic.yabr.analysis.execution.listener.BytecodeListener;
import com.tonic.yabr.analysis.execution.listener.CapableListener;
import com.tonic.yabr.analysis.execution.listener.ListenerCapability;
import com.tonic.yabr.analysis.execution.resolve.ClassResolver;
import com.tonic.yabr.analysis.execution.resolve.ResolutionException;
import com.tonic.yabr.analysis.execution.resolve.ResolvedField;
import com.tonic.yabr.analysis.execution.resolve.ResolvedMethod;
import com.tonic.yabr.analysis.execution.state.ConcreteValue;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import com.tonic.yabr.parser.attribute.table.ExceptionTableEntry;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.DoubleItem;
import com.tonic.yabr.parser.constpool.FloatItem;
import com.tonic.yabr.parser.constpool.IntegerItem;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.LongItem;
import com.tonic.yabr.parser.constpool.StringRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;
import com.tonic.yabr.util.Modifiers;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.tonic.yabr.util.Opcode.*;

/**
 * Interpreter that executes JVM bytecode over an explicit call stack, dispatching each instruction
 * and modeling invocation, field, heap, and exception semantics.
 */
public final class BytecodeEngine
{

    private final BytecodeContext context;
    private final CallStack callStack;
    private final OpcodeDispatcher dispatcher;
    private final List<BytecodeListener> listeners;
    private final EnumSet<ListenerCapability> aggregateCapabilities;
    private final InvocationHandler invocationHandler;
    private final Set<String> initializedClasses;

    private volatile boolean interrupted;
    private long instructionCount;
    private ConcreteValue lastReturnValue;
    private ObjectInstance lastException;

    private final ConcurrentHashMap<String, Integer> methodCallCounts = new ConcurrentHashMap<>();
    private static final int LOOP_DETECTION_THRESHOLD = 5;
    private static final boolean LOOP_DEBUG = false;
    private static final boolean TRACE_INSTRUCTIONS = false;

    /**
     * Creates an engine configured by the given context, choosing the invocation handler by mode.
     * @param context the execution configuration
     * @throws IllegalArgumentException if context is null
     */
    public BytecodeEngine(BytecodeContext context)
    {
        if (context == null)
        {
            throw new IllegalArgumentException("Context cannot be null");
        }
        this.context = context;
        this.callStack = new CallStack(context.getMaxCallDepth());
        this.dispatcher = new OpcodeDispatcher();
        this.listeners = new ArrayList<>();
        this.aggregateCapabilities = EnumSet.noneOf(ListenerCapability.class);
        this.initializedClasses = ConcurrentHashMap.newKeySet();
        this.interrupted = false;
        this.instructionCount = 0;

        if (context.getInvocationHandler() != null)
        {
            this.invocationHandler = context.getInvocationHandler();
        }
        else if (context.getMode() == ExecutionMode.RECURSIVE)
        {
            this.invocationHandler = new RecursiveHandler(context.getClassResolver(), context.getNativeRegistry());
        }
        else
        {
            this.invocationHandler = null;
        }
    }

    /**
     * @return the call stack
     */
    public CallStack getCallStack()
    {
        return callStack;
    }

    /**
     * @return the instruction count
     */
    public long getInstructionCount()
    {
        return instructionCount;
    }

    /**
     * @return the last return value
     */
    public ConcreteValue getLastReturnValue()
    {
        return lastReturnValue;
    }

    /**
     * Runs the given method to completion, honoring the instruction budget, depth limit, and
     * interrupt requests.
     * @param method the method to execute
     * @param args argument values for the initial frame
     * @return the execution outcome with statistics
     */
    public BytecodeResult execute(MethodEntry method, ConcreteValue... args)
    {
        if ("<clinit>".equals(method.getName()))
        {
            String className = method.getClassFile().getClassName();
            initializedClasses.add(className);
        }

        boolean wasInterrupted = interrupted;
        reset();

        if (wasInterrupted)
        {
            BytecodeResult result = BytecodeResult.interrupted().withStatistics(0, 0);
            notifyExecutionEnd(result);
            return result;
        }

        long startTime = System.nanoTime();
        notifyExecutionStart(method);

        try
        {
            StackFrame frame = new StackFrame(method, args);
            callStack.push(frame);
            notifyFramePush(frame);

            while (!callStack.isEmpty() && !interrupted)
            {
                if (instructionCount >= context.getMaxInstructions())
                {
                    long elapsed = System.nanoTime() - startTime;
                    BytecodeResult result = BytecodeResult.instructionLimit(instructionCount).withStatistics(instructionCount, elapsed);
                    notifyExecutionEnd(result);
                    return result;
                }

                if (LOOP_DEBUG && instructionCount > 0 && instructionCount % 100 == 0)
                {
                    System.out.println("[LOOP-DEBUG] Progress: " + instructionCount + " instructions, depth=" + callStack.depth());
                    StackFrame top = callStack.peek();
                    if (top != null)
                    {
                        System.out.println("[LOOP-DEBUG] Current: " + top.getMethodSignature() + " pc=" + top.getPC());
                    }
                }

                StackFrame current = callStack.peek();

                if (current.isCompleted())
                {
                    handleFrameCompletion();
                    continue;
                }

                Instruction instr = current.getCurrentInstruction();
                if (instr == null)
                {
                    current.complete(ConcreteValue.nullRef());
                    continue;
                }

                if (TRACE_INSTRUCTIONS)
                {
                    System.out.println("[TRACE] #" + instructionCount + " " +
                        current.getMethodSignature() + " pc=" + current.getPC() +
                        " op=" + instr.getOpcode() + " (" + instr.getClass().getSimpleName() + ")");
                }

                notifyBeforeInstruction(current, instr);

                try
                {
                    EngineDispatchContext dispatchContext = new EngineDispatchContext(current);
                    DispatchResult result = dispatcher.dispatch(current, dispatchContext);
                    instructionCount++;

                    handleDispatchResult(result, current, dispatchContext);
                    notifyAfterInstruction(current, instr);

                }
                catch (Exception e)
                {
                    if (TRACE_INSTRUCTIONS)
                    {
                        System.out.println("[TRACE] JAVA EXCEPTION: " + e.getClass().getName() + ": " + e.getMessage());
                        e.printStackTrace(System.out);
                    }
                    ObjectInstance exceptionObj = wrapException(e);
                    if (!tryHandleException(current, exceptionObj))
                    {
                        current.completeExceptionally(exceptionObj);
                    }
                }
            }

            if (interrupted)
            {
                long elapsed = System.nanoTime() - startTime;
                BytecodeResult result = BytecodeResult.interrupted().withStatistics(instructionCount, elapsed);
                notifyExecutionEnd(result);
                return result;
            }

            long elapsed = System.nanoTime() - startTime;
            BytecodeResult result;
            if (lastException != null)
            {
                List<String> trace = buildStackTrace();
                result = BytecodeResult.exception(lastException, trace).withStatistics(instructionCount, elapsed);
            }
            else
            {
                result = BytecodeResult.completed(lastReturnValue).withStatistics(instructionCount, elapsed);
            }
            if (LOOP_DEBUG)
            {
                printMethodCallSummary();
            }
            notifyExecutionEnd(result);
            return result;

        }
        catch (StackOverflowError e)
        {
            List<String> trace = buildStackTrace();
            trace.add("Stack overflow at depth: " + callStack.depth());
            long elapsed = System.nanoTime() - startTime;
            BytecodeResult result = BytecodeResult.depthLimit(callStack.depth()).withStatistics(instructionCount, elapsed);
            notifyExecutionEnd(result);
            return result;
        }
    }

    /**
     * Executes a single instruction (or completes the top frame) of an in-progress execution.
     * @return true if frames remain on the call stack, false when execution has finished
     */
    public boolean step()
    {
        if (callStack.isEmpty() || interrupted)
        {
            return false;
        }

        StackFrame current = callStack.peek();
        if (current.isCompleted())
        {
            handleFrameCompletion();
            return !callStack.isEmpty();
        }

        Instruction instr = current.getCurrentInstruction();
        if (instr == null)
        {
            current.complete(ConcreteValue.nullRef());
            return !callStack.isEmpty();
        }

        notifyBeforeInstruction(current, instr);

        EngineDispatchContext dispatchContext = new EngineDispatchContext(current);
        DispatchResult result = dispatcher.dispatch(current, dispatchContext);
        instructionCount++;

        handleDispatchResult(result, current, dispatchContext);
        notifyAfterInstruction(current, instr);

        return !callStack.isEmpty();
    }

    /**
     * Registers an execution listener, merging its declared capabilities into the aggregate set.
     * @param listener the listener to add; ignored if null
     * @return this engine
     */
    public BytecodeEngine addListener(BytecodeListener listener)
    {
        if (listener != null)
        {
            listeners.add(listener);
            if (listener instanceof CapableListener)
            {
                Set<ListenerCapability> caps = ((CapableListener) listener).getCapabilities();
                if (caps != null)
                {
                    aggregateCapabilities.addAll(caps);
                }
            }
        }
        return this;
    }

    private boolean hasCapability(ListenerCapability capability)
    {
        return aggregateCapabilities.contains(ListenerCapability.ALL_OPERATIONS) ||
               aggregateCapabilities.contains(capability);
    }

    /**
     * Requests that the current execution stop at the next instruction boundary.
     */
    public void interrupt()
    {
        this.interrupted = true;
    }

    /**
     * Clears all execution state so the engine can run another method.
     */
    public void reset()
    {
        callStack.clear();
        instructionCount = 0;
        interrupted = false;
        lastReturnValue = ConcreteValue.nullRef();
        lastException = null;
        methodCallCounts.clear();
    }

    /**
     * @return the frame on top of the call stack, or null if the stack is empty
     */
    public StackFrame getCurrentFrame()
    {
        return callStack.isEmpty() ? null : callStack.peek();
    }

    /**
     * Runs the static initializer of the named class (and its superclasses) at most once, on a
     * fresh engine sharing this engine's initialized-class set.
     * @param className internal name of the class to initialize
     * @return true if the class initialized cleanly or needs no initialization, false if its
     *         static initializer did not complete
     */
    public boolean ensureClassInitialized(String className)
    {
        if (initializedClasses.contains(className))
        {
            return true;
        }

        initializedClasses.add(className);

        try
        {
            ClassFile cf = context.getClassResolver().getClassPool().get(className);
            if (cf != null)
            {
                String superName = cf.getSuperClassName();
                if (superName != null && !superName.equals("java/lang/Object"))
                {
                    ensureClassInitialized(superName);
                }

                MethodEntry clinitMethod = null;
                for (MethodEntry m : cf.getMethods())
                {
                    if (m.getName().equals("<clinit>") && m.getDesc().equals("()V"))
                    {
                        clinitMethod = m;
                        break;
                    }
                }

                if (clinitMethod != null && clinitMethod.getCodeAttribute() != null)
                {
                    BytecodeEngine clinitEngine = new BytecodeEngine(context);
                    clinitEngine.initializedClasses.addAll(this.initializedClasses);
                    BytecodeResult result = clinitEngine.execute(clinitMethod);
                    if (result.getStatus() != BytecodeResult.Status.COMPLETED)
                    {
                        // clinit did not complete; the class is marked initialized (JVM semantics) but
                        // report the failure so callers can distinguish it from a clean init.
                        return false;
                    }
                }
            }
        }
        catch (Exception e)
        {
            // Class not found or resolution error - continue gracefully
        }

        return true;
    }

    private void handleFrameCompletion()
    {
        StackFrame completed = callStack.pop();
        ConcreteValue returnVal = completed.getReturnValue();
        notifyFramePop(completed, returnVal);

        if (completed.getException() == null && returnVal != null)
        {
            notifyMethodReturn(completed, returnVal);
        }

        if (callStack.isEmpty())
        {
            if (completed.getException() != null)
            {
                lastException = completed.getException();
            }
            else
            {
                lastReturnValue = returnVal;
                if (lastReturnValue == null)
                {
                    lastReturnValue = ConcreteValue.nullRef();
                }
            }
            return;
        }

        StackFrame caller = callStack.peek();

        if (completed.getException() != null)
        {
            ObjectInstance exception = completed.getException();
            if (!tryHandleException(caller, exception))
            {
                caller.completeExceptionally(exception);
            }
        }
        else
        {
            ConcreteValue returnValue = completed.getReturnValue();
            if (returnValue != null)
            {
                caller.getStack().push(returnValue);
            }
            caller.advancePC(caller.getCurrentInstruction().getLength());
        }
    }

    private void handleDispatchResult(DispatchResult result, StackFrame frame, EngineDispatchContext ctx)
    {
        switch (result)
        {
            case CONTINUE:

            case CHECKCAST:
            case INSTANCEOF:
                break;

            case BRANCH:
                int fromPC = frame.getPC();
                int target = ctx.getBranchTarget();
                notifyBranch(frame, fromPC, target, true);
                frame.setPC(target);
                break;

            case RETURN:
                int returnOpcode = frame.getCurrentInstruction().getOpcode();
                ConcreteValue returnValue;
                if (returnOpcode == RETURN_.getCode())
                {
                    returnValue = null;
                }
                else if (frame.getStack().isEmpty())
                {
                    returnValue = ConcreteValue.nullRef();
                }
                else
                {
                    returnValue = frame.getStack().pop();
                }
                frame.complete(returnValue);
                break;

            case INVOKE:
                handleInvoke(frame, ctx);
                break;

            case INVOKE_DYNAMIC:
                handleInvokeDynamic(frame, ctx);
                break;

            case FIELD_GET:
                handleFieldGet(frame, ctx);
                break;

            case FIELD_PUT:
                handleFieldPut(frame, ctx);
                break;

            case NEW_OBJECT:
                handleNewObject(frame, ctx);
                break;

            case NEW_ARRAY:
                handleNewArray(frame, ctx);
                break;

            case ATHROW:
                handleAthrow(frame);
                break;

            case CONSTANT_DYNAMIC:
                handleConstantDynamic(frame, ctx);
                break;

            case METHOD_HANDLE:
                handleMethodHandle(frame, ctx);
                break;

            case METHOD_TYPE:
                handleMethodType(frame, ctx);
                break;

            default:
                throw new IllegalStateException("Unhandled dispatch result: " + result);
        }
    }

    private void handleConstantDynamic(StackFrame frame, EngineDispatchContext ctx) { //TODO
        ConstantDynamicInfo info = ctx.getPendingConstantDynamic();
        String returnType = info.getDescriptor();

        if ("J".equals(returnType))
        {
            frame.getStack().pushLong(0L);
        }
        else if ("D".equals(returnType))
        {
            frame.getStack().pushDouble(0.0);
        }
        else if ("F".equals(returnType))
        {
            frame.getStack().pushFloat(0.0f);
        }
        else if ("I".equals(returnType) || "Z".equals(returnType) ||
                   "B".equals(returnType) || "C".equals(returnType) || "S".equals(returnType))
        {
            frame.getStack().pushInt(0);
        }
        else
        {
            ObjectInstance obj = context.getHeapManager().newObject("java/lang/Object");
            frame.getStack().pushReference(obj);
        }

        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleMethodHandle(StackFrame frame, EngineDispatchContext ctx) { //TODO
        ObjectInstance mh = context.getHeapManager().newObject("java/lang/invoke/MethodHandle");
        frame.getStack().pushReference(mh);
        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleMethodType(StackFrame frame, EngineDispatchContext ctx) { //TODO
        ObjectInstance mt = context.getHeapManager().newObject("java/lang/invoke/MethodType");
        frame.getStack().pushReference(mt);
        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleInvoke(StackFrame frame, EngineDispatchContext ctx)
    {
        MethodInfo methodInfo = ctx.getPendingInvoke();
        String descriptor = methodInfo.getDescriptor();

        if (methodInfo.isStatic())
        {
            ensureClassInitialized(methodInfo.getOwnerClass());
        }

        if (context.getMode() == ExecutionMode.RECURSIVE && invocationHandler != null)
        {
            ConcreteValue[] args = extractArguments(frame, descriptor);
            ObjectInstance receiver = null;
            if (!methodInfo.isStatic())
            {
                ConcreteValue receiverVal = frame.getStack().pop();
                if (!receiverVal.isNull())
                {
                    receiver = receiverVal.asReference();
                }
            }

            MethodEntry targetMethod = resolveMethod(methodInfo);
            if (targetMethod == null)
            {
                if (tryNativeInvoke(frame, methodInfo, receiver, args))
                {
                    return;
                }
                // args + receiver were already popped above (:478/:481); only produce the result.
                pushStubResult(frame, descriptor);
                return;
            }

            InvocationResult result;
            if (methodInfo.isSpecial())
            {
                result = handleSpecialInvoke(targetMethod, receiver, args);
            }
            else
            {
                result = invocationHandler.invoke(targetMethod, receiver, args, createInvocationContext());
            }

            if (result.isPushFrame())
            {
                StackFrame newFrame = result.getNewFrame();
                if (TRACE_INSTRUCTIONS)
                {
                    System.out.println("[TRACE] CALL -> " + newFrame.getMethodSignature());
                }
                if (LOOP_DEBUG)
                {
                    String methodKey = newFrame.getMethodSignature();
                    int count = methodCallCounts.merge(methodKey, 1, Integer::sum);
                    if (count >= LOOP_DETECTION_THRESHOLD)
                    {
                        System.out.println("[LOOP-DEBUG] Method called " + count + " times: " + methodKey);
                        if (count == LOOP_DETECTION_THRESHOLD)
                        {
                            System.out.println("[LOOP-DEBUG] Call stack depth: " + callStack.depth());
                            System.out.println("[LOOP-DEBUG] Instruction count: " + instructionCount);
                            for (StackFrame sf : callStack.topToBottom())
                            {
                                System.out.println("[LOOP-DEBUG]   -> " + sf.getMethodSignature() + " pc=" + sf.getPC());
                            }
                        }
                    }
                }
                notifyMethodCall(frame, targetMethod, args);
                callStack.push(newFrame);
                notifyFramePush(newFrame);
            }
            else if (result.isNativeHandled())
            {
                ConcreteValue returnVal = result.getReturnValue();
                String returnType = getReturnType(descriptor);
                if (returnVal != null && !"V".equals(returnType))
                {
                    frame.getStack().push(returnVal);
                }
                frame.advancePC(frame.getCurrentInstruction().getLength());
            }
            else if (result.isException())
            {
                frame.completeExceptionally(result.getException());
            }
            else
            {
                frame.advancePC(frame.getCurrentInstruction().getLength());
            }
        }
        else
        {
            stubInvoke(frame, descriptor, methodInfo.isStatic());
        }
    }

    private boolean tryNativeInvoke(StackFrame frame, MethodInfo methodInfo, ObjectInstance receiver, ConcreteValue[] args)
    {
        NativeRegistry nativeRegistry = getNativeRegistry();
        if (nativeRegistry == null)
        {
            return false;
        }

        String owner = methodInfo.getOwnerClass();
        String name = methodInfo.getMethodName();
        String desc = methodInfo.getDescriptor();

        boolean hasHandler = nativeRegistry.hasHandler(owner, name, desc);
        if (!hasHandler)
        {
            return false;
        }

        try
        {
            NativeContext nativeContext = new NativeContext() {
                @Override
                public HeapManager getHeapManager()
                {
                    return context.getHeapManager();
                }
                @Override
                public ClassResolver getClassResolver()
                {
                    return context.getClassResolver();
                }
                @Override
                public ObjectInstance createString(String value)
                {
                    return context.getHeapManager().internString(value);
                }
                @Override
                public ObjectInstance createException(String className, String message)
                {
                    ObjectInstance exception = context.getHeapManager().newObject(className);
                    if (message != null)
                    {
                        ObjectInstance messageStr = context.getHeapManager().internString(message);
                        exception.setField(className, "detailMessage", "Ljava/lang/String;", messageStr);
                    }
                    return exception;
                }
            };

            ConcreteValue result = nativeRegistry.execute(owner, name, desc, receiver, args, nativeContext);
            String returnType = getReturnType(desc);
            if (!"V".equals(returnType) && result != null)
            {
                frame.getStack().push(result);
            }
            frame.advancePC(frame.getCurrentInstruction().getLength());
            return true;
        }
        catch (NativeException e)
        {
            ObjectInstance exception = context.getHeapManager().newObject(e.getExceptionClass());
            if (e.getMessage() != null)
            {
                ObjectInstance messageStr = context.getHeapManager().internString(e.getMessage());
                exception.setField("java/lang/Throwable", "detailMessage", "Ljava/lang/String;", messageStr);
            }
            frame.completeExceptionally(exception);
            return true;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private NativeRegistry getNativeRegistry()
    {
        return context.getNativeRegistry();
    }

    private InvocationResult handleSpecialInvoke(MethodEntry targetMethod, ObjectInstance receiver, ConcreteValue[] args)
    {
        NativeRegistry nativeRegistry = getNativeRegistry();
        if (nativeRegistry != null && nativeRegistry.hasHandler(targetMethod))
        {
            try
            {
                NativeContext nativeContext = new NativeContext() {
                    @Override
                    public HeapManager getHeapManager()
                    {
                        return context.getHeapManager();
                    }
                    @Override
                    public ClassResolver getClassResolver()
                    {
                        return context.getClassResolver();
                    }
                    @Override
                    public ObjectInstance createString(String value)
                    {
                        return context.getHeapManager().internString(value);
                    }
                    @Override
                    public ObjectInstance createException(String className, String message)
                    {
                        ObjectInstance exception = context.getHeapManager().newObject(className);
                        if (message != null)
                        {
                            ObjectInstance messageStr = context.getHeapManager().internString(message);
                            exception.setField(className, "detailMessage", "Ljava/lang/String;", messageStr);
                        }
                        return exception;
                    }
                };
                ConcreteValue result = nativeRegistry.execute(targetMethod, receiver, args, nativeContext);
                return InvocationResult.nativeHandled(result);
            }
            catch (NativeException e)
            {
                ObjectInstance exception = context.getHeapManager().newObject(e.getExceptionClass());
                if (e.getMessage() != null)
                {
                    ObjectInstance messageStr = context.getHeapManager().internString(e.getMessage());
                    exception.setField("java/lang/Throwable", "detailMessage", "Ljava/lang/String;", messageStr);
                }
                return InvocationResult.exception(exception);
            }
            catch (Exception e)
            {
                ObjectInstance exception = context.getHeapManager().newObject("java/lang/Exception");
                if (e.getMessage() != null)
                {
                    ObjectInstance messageStr = context.getHeapManager().internString(e.getMessage());
                    exception.setField("java/lang/Throwable", "detailMessage", "Ljava/lang/String;", messageStr);
                }
                return InvocationResult.exception(exception);
            }
        }

        if (targetMethod.getCodeAttribute() == null)
        {
            return InvocationResult.nativeHandled(ConcreteValue.nullRef());
        }

        ConcreteValue[] frameArgs = buildSpecialFrameArgs(targetMethod, receiver, args);
        StackFrame newFrame = new StackFrame(targetMethod, frameArgs);
        return InvocationResult.pushFrame(newFrame);
    }

    private ConcreteValue[] buildSpecialFrameArgs(MethodEntry method, ObjectInstance receiver, ConcreteValue[] args)
    {
        boolean isStatic = (method.getAccess() & Modifiers.STATIC) != 0;
        if (isStatic)
        {
            return args != null ? args : new ConcreteValue[0];
        }

        ConcreteValue receiverValue = receiver != null ?
            ConcreteValue.reference(receiver) : ConcreteValue.nullRef();

        ConcreteValue[] frameArgs = new ConcreteValue[1 + (args != null ? args.length : 0)];
        frameArgs[0] = receiverValue;
        if (args != null)
        {
            System.arraycopy(args, 0, frameArgs, 1, args.length);
        }
        return frameArgs;
    }

    private void stubInvoke(StackFrame frame, String descriptor, boolean isStatic)
    {
        int paramCount = getParameterCount(descriptor);
        for (int i = 0; i < paramCount; i++)
        {
            frame.getStack().pop();
        }

        if (!isStatic)
        {
            frame.getStack().pop();
        }

        pushStubResult(frame, descriptor);
    }

    /**
     * Pushes a default return value (if any) for a stubbed call and advances the PC, without popping anything.
     */
    private void pushStubResult(StackFrame frame, String descriptor)
    {
        String returnType = getReturnType(descriptor);
        if (!"V".equals(returnType))
        {
            if (returnType.startsWith("L") || returnType.startsWith("["))
            {
                ObjectInstance result = context.getHeapManager().newObject("java/lang/Object");
                frame.getStack().pushReference(result);
            }
            else if ("J".equals(returnType))
            {
                frame.getStack().pushLong(0L);
            }
            else if ("D".equals(returnType))
            {
                frame.getStack().pushDouble(0.0);
            }
            else if ("F".equals(returnType))
            {
                frame.getStack().pushFloat(0.0f);
            }
            else
            {
                frame.getStack().pushInt(0);
            }
        }

        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private ConcreteValue[] extractArguments(StackFrame frame, String descriptor)
    {
        int paramCount = getParameterCount(descriptor);
        ConcreteValue[] args = new ConcreteValue[paramCount];
        for (int i = paramCount - 1; i >= 0; i--)
        {
            args[i] = frame.getStack().pop();
        }
        return args;
    }

    private int getParameterCount(String descriptor)
    {
        if (descriptor == null || !descriptor.startsWith("("))
        {
            return 0;
        }

        int count = 0;
        int i = 1;
        while (i < descriptor.length() && descriptor.charAt(i) != ')')
        {
            char c = descriptor.charAt(i);
            switch (c)
            {
                case 'L':
                    count++;
                    while (i < descriptor.length() && descriptor.charAt(i) != ';')
                    {
                        i++;
                    }
                    i++;
                    break;
                case '[':
                    count++;
                    while (i < descriptor.length() && descriptor.charAt(i) == '[')
                    {
                        i++;
                    }
                    if (i < descriptor.length() && descriptor.charAt(i) == 'L')
                    {
                        while (i < descriptor.length() && descriptor.charAt(i) != ';')
                        {
                            i++;
                        }
                    }
                    i++;
                    break;
                default:
                    count++;
                    i++;
                    break;
            }
        }
        return count;
    }

    private MethodEntry resolveMethod(MethodInfo methodInfo)
    {
        try
        {
            ResolvedMethod resolved = context.getClassResolver().resolveMethod(
                methodInfo.getOwnerClass(),
                methodInfo.getMethodName(),
                methodInfo.getDescriptor()
            );
            return resolved != null ? resolved.getMethod() : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private InvocationContext createInvocationContext()
    {
        return new InvocationContext() {
            @Override
            public CallStack getCallStack()
            {
                return callStack;
            }

            @Override
            public HeapManager getHeapManager()
            {
                return context.getHeapManager();
            }

            @Override
            public ClassResolver getClassResolver()
            {
                return context.getClassResolver();
            }
        };
    }

    private void handleInvokeDynamic(StackFrame frame, EngineDispatchContext ctx) { //TODO
        InvokeDynamicInfo info = ctx.getPendingInvokeDynamic();
        int paramSlots = info.getParameterSlots();

        for (int i = 0; i < paramSlots; i++)
        {
            frame.getStack().pop();
        }

        String returnType = info.getReturnType();
        if (!"V".equals(returnType))
        {
            if (info.isStringConcat())
            {
                ObjectInstance strResult = context.getHeapManager().internString("<concat>");
                frame.getStack().pushReference(strResult);
            }
            else if (returnType.startsWith("L") || returnType.startsWith("["))
            {
                ObjectInstance lambdaProxy = context.getHeapManager().newObject("java/lang/Object");
                frame.getStack().pushReference(lambdaProxy);
            }
            else if ("J".equals(returnType))
            {
                frame.getStack().pushLong(0L);
            }
            else if ("D".equals(returnType))
            {
                frame.getStack().pushDouble(0.0);
            }
            else if ("F".equals(returnType))
            {
                frame.getStack().pushFloat(0.0f);
            }
            else
            {
                frame.getStack().pushInt(0);
            }
        }

        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleFieldGet(StackFrame frame, EngineDispatchContext ctx)
    {
        FieldInfo fieldInfo = ctx.getPendingFieldAccess();
        String descriptor = fieldInfo.getDescriptor();
        String name = fieldInfo.getFieldName();
        String owner = declaringClass(fieldInfo.getOwnerClass(), name, descriptor);

        if (fieldInfo.isStatic())
        {
            ensureClassInitialized(owner);
            Object value = context.getHeapManager().getStaticField(owner, name, descriptor);
            if (value == null)
            {
                // A JDK class's <clinit> cannot run here, so its compile-time constants (e.g.
                // Integer.MAX_VALUE) would read as the 0 default; supply the known value instead.
                value = JdkConstants.lookup(owner, name);
            }
            pushFieldValue(frame, descriptor, value);
        }
        else
        {
            ConcreteValue objRef = frame.getStack().pop();
            ObjectInstance obj = objRef.isNull() ? null : objRef.asReference();
            if (obj == null)
            {
                pushDefaultValue(frame, descriptor);
            }
            else
            {
                Object value = obj.getField(owner, name, descriptor);
                ConcreteValue wrappedValue = wrapStoredValue(value, descriptor);
                notifyFieldRead(obj, owner, name, descriptor, wrappedValue);
                pushFieldValue(frame, descriptor, value);
            }
        }

        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleFieldPut(StackFrame frame, EngineDispatchContext ctx)
    {
        FieldInfo fieldInfo = ctx.getPendingFieldAccess();
        String descriptor = fieldInfo.getDescriptor();
        String name = fieldInfo.getFieldName();
        String owner = declaringClass(fieldInfo.getOwnerClass(), name, descriptor);

        ConcreteValue value = frame.getStack().pop();

        if (fieldInfo.isStatic())
        {
            ensureClassInitialized(owner);
            context.getHeapManager().putStaticField(owner, name, descriptor, convertToStorable(value, descriptor));
        }
        else
        {
            ConcreteValue objRef = frame.getStack().pop();
            ObjectInstance obj = objRef.isNull() ? null : objRef.asReference();
            if (obj != null)
            {
                Object oldRaw = obj.getField(owner, name, descriptor);
                ConcreteValue oldValue = wrapStoredValue(oldRaw, descriptor);
                obj.setField(owner, name, descriptor, convertToStorable(value, descriptor));
                notifyFieldWrite(obj, owner, name, descriptor, oldValue, value);
            }
        }

        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private String declaringClass(String owner, String name, String descriptor)
    {
        ClassResolver resolver = context.getClassResolver();
        if (resolver == null || resolver.getClassPool() == null || resolver.getClassPool().get(owner) == null)
        {
            return owner;
        }
        try
        {
            ResolvedField field = resolver.resolveField(owner, name, descriptor);
            return field != null ? field.getDeclaringClass().getClassName() : owner;
        }
        catch (ResolutionException e)
        {
            return owner;
        }
    }

    private ConcreteValue wrapStoredValue(Object raw, String descriptor)
    {
        if (raw == null)
        {
            return ConcreteValue.nullRef();
        }
        char typeChar = descriptor.charAt(0);
        switch (typeChar)
        {
            case 'J':
                return ConcreteValue.longValue(raw instanceof Long ? (Long) raw : ((Number) raw).longValue());
            case 'D':
                return ConcreteValue.doubleValue(raw instanceof Double ? (Double) raw : ((Number) raw).doubleValue());
            case 'F':
                return ConcreteValue.floatValue(raw instanceof Float ? (Float) raw : ((Number) raw).floatValue());
            case 'I':
            case 'Z':
            case 'B':
            case 'C':
            case 'S':
                if (raw instanceof Boolean)
                {
                    return ConcreteValue.intValue((Boolean) raw ? 1 : 0);
                }
                else if (raw instanceof Character)
                {
                    return ConcreteValue.intValue((Character) raw);
                }
                else
                {
                    return ConcreteValue.intValue(((Number) raw).intValue());
                }
            case 'L':
            case '[':
                if (raw instanceof ObjectInstance)
                {
                    return ConcreteValue.reference((ObjectInstance) raw);
                }
                return ConcreteValue.nullRef();
            default:
                return ConcreteValue.nullRef();
        }
    }

    private void pushFieldValue(StackFrame frame, String descriptor, Object value)
    {
        if (value == null)
        {
            pushDefaultValue(frame, descriptor);
            return;
        }
        char typeChar = descriptor.charAt(0);
        switch (typeChar)
        {
            case 'J':
                frame.getStack().pushLong(value instanceof Long ? (Long) value : ((Number) value).longValue());
                break;
            case 'D':
                frame.getStack().pushDouble(value instanceof Double ? (Double) value : ((Number) value).doubleValue());
                break;
            case 'F':
                frame.getStack().pushFloat(value instanceof Float ? (Float) value : ((Number) value).floatValue());
                break;
            case 'I':
            case 'Z':
            case 'B':
            case 'C':
            case 'S':
                if (value instanceof Boolean)
                {
                    frame.getStack().pushInt((Boolean) value ? 1 : 0);
                }
                else if (value instanceof Character)
                {
                    frame.getStack().pushInt((Character) value);
                }
                else
                {
                    frame.getStack().pushInt(((Number) value).intValue());
                }
                break;
            case 'L':
            case '[':
                if (value instanceof ObjectInstance)
                {
                    frame.getStack().pushReference((ObjectInstance) value);
                }
                else
                {
                    frame.getStack().pushReference(null);
                }
                break;
            default:
                pushDefaultValue(frame, descriptor);
                break;
        }
    }

    private void pushDefaultValue(StackFrame frame, String descriptor)
    {
        char typeChar = descriptor.charAt(0);
        switch (typeChar)
        {
            case 'J':
                frame.getStack().pushLong(0L);
                break;
            case 'D':
                frame.getStack().pushDouble(0.0);
                break;
            case 'F':
                frame.getStack().pushFloat(0.0f);
                break;
            case 'L':
            case '[':
                frame.getStack().pushReference(null);
                break;
            default:
                frame.getStack().pushInt(0);
                break;
        }
    }

    private Object convertToStorable(ConcreteValue value, String descriptor)
    {
        if (value.isNull())
        {
            return null;
        }
        char typeChar = descriptor.charAt(0);
        switch (typeChar)
        {
            case 'J':
                return value.asLong();
            case 'D':
                return value.asDouble();
            case 'F':
                return value.asFloat();
            case 'Z':
                return value.asInt() != 0;
            case 'B':
                return (byte) value.asInt();
            case 'C':
                return (char) value.asInt();
            case 'S':
                return (short) value.asInt();
            case 'L':
            case '[':
                return value.asReference();
            default:
                return value.asInt();
        }
    }

    private void handleNewObject(StackFrame frame, EngineDispatchContext ctx)
    {
        String className = ctx.getPendingNewClass();
        ensureClassInitialized(className);
        ObjectInstance obj = context.getHeapManager().newObject(className);
        notifyObjectAllocation(obj);
        frame.getStack().pushReference(obj);
        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleNewArray(StackFrame frame, EngineDispatchContext ctx)
    {
        String className = ctx.getPendingNewClass();
        int[] dimensions = ctx.getPendingArrayDimensions();

        if (dimensions.length == 1)
        {
            ArrayInstance array = context.getHeapManager().newArray(className, dimensions[0]);
            notifyArrayAllocation(array);
            frame.getStack().pushReference(array);
        }
        else
        {
            ArrayInstance array = context.getHeapManager().newMultiArray(className, dimensions);
            notifyArrayAllocation(array);
            frame.getStack().pushReference(array);
        }

        frame.advancePC(frame.getCurrentInstruction().getLength());
    }

    private void handleAthrow(StackFrame frame)
    {
        ConcreteValue exceptionRef = frame.getStack().pop();
        if (exceptionRef.isNull())
        {
            throw new NullPointerException("Cannot throw null exception");
        }
        ObjectInstance exception = exceptionRef.asReference();

        if (TRACE_INSTRUCTIONS && exception != null)
        {
            String exClass = exception.getClassName();
            Object detailMsg = exception.getField("java/lang/Throwable", "detailMessage", "Ljava/lang/String;");
            String msgStr = null;
            if (detailMsg instanceof ObjectInstance)
            {
                msgStr = context.getHeapManager().extractString((ObjectInstance) detailMsg);
            }
            System.out.println("[TRACE] ATHROW " + exClass +
                (msgStr != null ? ": " + msgStr : "") +
                " at " + frame.getMethodSignature() + " pc=" + frame.getPC());
        }

        notifyExceptionThrow(frame, exception);

        if (!tryHandleException(frame, exception))
        {
            frame.completeExceptionally(exception);
        }
    }

    private boolean tryHandleException(StackFrame frame, ObjectInstance exception)
    {
        ExceptionTableEntry handler = findExceptionHandler(frame, exception);
        if (handler != null)
        {
            int handlerPC = handler.getHandlerPc();
            notifyExceptionCatch(frame, exception, handlerPC);
            frame.getStack().clear();
            frame.getStack().pushReference(exception);
            frame.setPC(handlerPC);
            return true;
        }
        return false;
    }

    private ExceptionTableEntry findExceptionHandler(StackFrame frame, ObjectInstance exception)
    {
        CodeAttribute codeAttr = frame.getMethod().getCodeAttribute();
        if (codeAttr == null)
        {
            return null;
        }

        int pc = frame.getPC();
        String exceptionType = exception.getClassName();

        for (ExceptionTableEntry entry : codeAttr.getExceptionTable())
        {
            if (pc >= entry.getStartPc() && pc < entry.getEndPc())
            {
                if (entry.getCatchType() == 0)
                {
                    return entry;
                }
                String catchTypeName = resolveCatchType(frame, entry.getCatchType());
                if (catchTypeName != null && isExceptionAssignable(exceptionType, catchTypeName))
                {
                    return entry;
                }
            }
        }
        return null;
    }

    private String resolveCatchType(StackFrame frame, int catchTypeIndex)
    {
        if (catchTypeIndex == 0)
        {
            return null;
        }
        ConstPool constPool = frame.getMethod().getClassFile().getConstPool();
        Item<?> item = constPool.getItem(catchTypeIndex);
        if (item instanceof ClassRefItem)
        {
            return ((ClassRefItem) item).getClassName();
        }
        return null;
    }

    private boolean isExceptionAssignable(String exceptionType, String catchType)
    {
        if (exceptionType == null || catchType == null)
        {
            return false;
        }
        if (exceptionType.equals(catchType))
        {
            return true;
        }
        ClassResolver resolver = context.getClassResolver();
        if (resolver != null)
        {
            return resolver.isAssignableFrom(catchType, exceptionType);
        }
        return false;
    }

    private ObjectInstance wrapException(Exception e)
    {
        try
        {
            String exceptionClass = mapJavaExceptionToInternalName(e.getClass());
            return context.getHeapManager().newObject(exceptionClass);
        }
        catch (Exception ex)
        {
            return context.getHeapManager().newObject("java/lang/Exception");
        }
    }

    private String mapJavaExceptionToInternalName(Class<?> exceptionClass)
    {
        String name = exceptionClass.getName().replace('.', '/');
        if (name.startsWith("java/lang/") || name.startsWith("java/io/") ||
            name.startsWith("java/util/") || name.startsWith("java/net/"))
            {
            return name;
        }
        return "java/lang/Exception";
    }

    private List<String> buildStackTrace()
    {
        List<String> trace = new ArrayList<>();
        for (StackFrame frame : callStack.topToBottom())
        {
            StringBuilder sb = new StringBuilder();
            sb.append(frame.getMethodSignature());
            sb.append(" (pc=").append(frame.getPC());

            int line = frame.getLineNumber();
            if (line >= 0)
            {
                sb.append(", line=").append(line);
            }
            sb.append(")");

            trace.add(sb.toString());
        }
        return trace;
    }

    private void printMethodCallSummary()
    {
        System.out.println("[LOOP-DEBUG] ===== Method Call Summary =====");
        System.out.println("[LOOP-DEBUG] Total instructions: " + instructionCount);
        System.out.println("[LOOP-DEBUG] Methods called (sorted by count):");
        methodCallCounts.entrySet().stream()
            .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
            .limit(20)
            .forEach(e -> System.out.println("[LOOP-DEBUG]   " + e.getValue() + "x: " + e.getKey()));
        System.out.println("[LOOP-DEBUG] ================================");
    }

    private void notifyBeforeInstruction(StackFrame frame, Instruction instr)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.beforeInstruction(frame, instr);
        }
    }

    private void notifyAfterInstruction(StackFrame frame, Instruction instr)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.afterInstruction(frame, instr);
        }
    }

    private void notifyObjectAllocation(ObjectInstance instance)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onObjectAllocation(instance);
        }
    }

    private void notifyArrayAllocation(ArrayInstance array)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onArrayAllocation(array);
        }
    }

    private void notifyFieldWrite(ObjectInstance instance, String owner, String fieldName, String descriptor, ConcreteValue oldValue, ConcreteValue newValue)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onFieldWrite(instance, owner, fieldName, descriptor, oldValue, newValue);
        }
    }

    private void notifyExecutionStart(MethodEntry method)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onExecutionStart(method);
        }
    }

    private void notifyExecutionEnd(BytecodeResult result)
    {
        com.tonic.yabr.analysis.execution.result.BytecodeResult listenerResult;
        if (result.getStatus() == BytecodeResult.Status.COMPLETED)
        {
            listenerResult = com.tonic.yabr.analysis.execution.result.BytecodeResult.success(result.getReturnValue());
        }
        else if (result.getStatus() == BytecodeResult.Status.EXCEPTION)
        {
            ObjectInstance exObj = result.getException();
            String exMsg = buildExceptionMessage(exObj, result.getStackTrace());
            listenerResult = com.tonic.yabr.analysis.execution.result.BytecodeResult.failure(new RuntimeException(exMsg));
        }
        else
        {
            listenerResult = com.tonic.yabr.analysis.execution.result.BytecodeResult.incomplete();
        }
        for (BytecodeListener listener : listeners)
        {
            listener.onExecutionEnd(listenerResult);
        }
    }

    private void notifyFramePush(StackFrame frame)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onFramePush(frame);
        }
    }

    private void notifyFramePop(StackFrame frame, ConcreteValue returnValue)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onFramePop(frame, returnValue);
        }
    }

    private void notifyMethodCall(StackFrame caller, MethodEntry target, ConcreteValue[] args)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onMethodCall(caller, target, args);
        }
    }

    private void notifyMethodReturn(StackFrame frame, ConcreteValue returnValue)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onMethodReturn(frame, returnValue);
        }
    }

    private void notifyExceptionThrow(StackFrame frame, ObjectInstance exception)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onExceptionThrow(frame, exception);
        }
    }

    private void notifyExceptionCatch(StackFrame frame, ObjectInstance exception, int handlerPC)
    {
        for (BytecodeListener listener : listeners)
        {
            listener.onExceptionCatch(frame, exception, handlerPC);
        }
    }

    private void notifyBranch(StackFrame frame, int fromPC, int toPC, boolean taken)
    {
        if (!hasCapability(ListenerCapability.BRANCH_OPERATIONS))
        {
            return;
        }
        for (BytecodeListener listener : listeners)
        {
            listener.onBranch(frame, fromPC, toPC, taken);
        }
    }

    private void notifyFieldRead(ObjectInstance instance, String owner, String fieldName, String descriptor, ConcreteValue value)
    {
        if (!hasCapability(ListenerCapability.FIELD_OPERATIONS))
        {
            return;
        }
        for (BytecodeListener listener : listeners)
        {
            listener.onFieldRead(instance, owner, fieldName, descriptor, value);
        }
    }

    private String buildExceptionMessage(ObjectInstance exObj, List<String> stackTrace)
    {
        StringBuilder sb = new StringBuilder();
        if (exObj != null)
        {
            sb.append(exObj.getClassName());
            Object detailMsg = exObj.getField("java/lang/Throwable", "detailMessage", "Ljava/lang/String;");
            if (detailMsg instanceof ObjectInstance)
            {
                String msg = context.getHeapManager().extractString((ObjectInstance) detailMsg);
                if (msg != null && !msg.isEmpty())
                {
                    sb.append(": ").append(msg);
                }
            }
        }
        else
        {
            sb.append("Unknown exception");
        }
        if (stackTrace != null && !stackTrace.isEmpty())
        {
            sb.append("\n  VM Stack Trace:");
            for (String frame : stackTrace)
            {
                sb.append("\n    at ").append(frame);
            }
        }
        return sb.toString();
    }

    private String getReturnType(String descriptor)
    {
        if (descriptor == null)
        {
            return "V";
        }
        int parenIndex = descriptor.indexOf(')');
        if (parenIndex >= 0 && parenIndex < descriptor.length() - 1)
        {
            return descriptor.substring(parenIndex + 1);
        }
        return "V";
    }

    private class EngineDispatchContext implements DispatchContext
    {
        private final StackFrame frame;
        private MethodInfo pendingInvoke;
        private FieldInfo pendingFieldAccess;
        private String pendingNewClass;
        private int[] pendingArrayDimensions;
        private int branchTarget;
        private InvokeDynamicInfo pendingInvokeDynamic;
        private MethodHandleInfo pendingMethodHandle;
        private MethodTypeInfo pendingMethodType;
        private ConstantDynamicInfo pendingConstantDynamic;

        EngineDispatchContext(StackFrame frame)
        {
            this.frame = frame;
        }

        private ConstPool getConstPool()
        {
            return frame.getMethod().getClassFile().getConstPool();
        }

        @Override
        public int resolveIntConstant(int index)
        {
            Item<?> item = getConstPool().getItem(index);
            if (item instanceof IntegerItem)
            {
                return ((IntegerItem) item).getValue();
            }
            return 0;
        }

        @Override
        public long resolveLongConstant(int index)
        {
            Item<?> item = getConstPool().getItem(index);
            if (item instanceof LongItem)
            {
                return ((LongItem) item).getValue();
            }
            return 0L;
        }

        @Override
        public float resolveFloatConstant(int index)
        {
            Item<?> item = getConstPool().getItem(index);
            if (item instanceof FloatItem)
            {
                return ((FloatItem) item).getValue();
            }
            return 0.0f;
        }

        @Override
        public double resolveDoubleConstant(int index)
        {
            Item<?> item = getConstPool().getItem(index);
            if (item instanceof DoubleItem)
            {
                return ((DoubleItem) item).getValue();
            }
            return 0.0;
        }

        @Override
        public String resolveStringConstant(int index)
        {
            Item<?> item = getConstPool().getItem(index);
            if (item instanceof StringRefItem)
            {
                int stringIndex = ((StringRefItem) item).getValue();
                Item<?> utf8Item = getConstPool().getItem(stringIndex);
                if (utf8Item instanceof Utf8Item)
                {
                    return ((Utf8Item) utf8Item).getValue();
                }
            }
            else if (item instanceof Utf8Item)
            {
                return ((Utf8Item) item).getValue();
            }
            return "";
        }

        @Override
        public ObjectInstance resolveStringObject(int index)
        {
            String value = resolveStringConstant(index);
            return context.getHeapManager().internString(value);
        }

        @Override
        public ObjectInstance resolveClassConstant(int index)
        {
            return context.getHeapManager().newObject("java/lang/Class");
        }

        @Override
        public ArrayInstance getArray(ObjectInstance ref)
        {
            if (ref instanceof ArrayInstance)
            {
                return (ArrayInstance) ref;
            }
            throw new IllegalArgumentException("Object is not an array: " + ref);
        }

        @Override
        public void checkArrayBounds(ArrayInstance array, int index)
        {
            if (index < 0 || index >= array.getLength())
            {
                throw new ArrayIndexOutOfBoundsException("Index " + index + " out of bounds for length " + array.getLength());
            }
        }

        @Override
        public void checkNullReference(ObjectInstance ref, String operation)
        {
            if (ref == null)
            {
                throw new NullPointerException("Null reference in " + operation);
            }
        }

        @Override
        public FieldInfo resolveField(int cpIndex)
        {
            return new FieldInfo("Owner", "field", "I", false);
        }

        @Override
        public MethodInfo resolveMethod(int cpIndex)
        {
            return new MethodInfo("Owner", "method", "()V", false, false);
        }

        @Override
        public boolean isInstanceOf(ObjectInstance obj, String className)
        {
            if (obj.isInstanceOf(className))
            {
                return true;
            }
            ClassResolver resolver = context.getClassResolver();
            if (resolver == null)
            {
                return false;
            }
            String actual = obj.getClassName();
            if (resolver.isAssignableFrom(className, actual))
            {
                return true;
            }
            // The hierarchy can only disprove a relationship when both types are loaded. When either
            // side is an unresolved library type (e.g. java/util/ArrayList vs java/util/List with the
            // JDK not in the pool), the engine cannot prove the types unrelated; a verified class
            // file's casts are almost always valid, so it must not manufacture a mismatch the real
            // JVM would not produce.
            return resolver.getClassPool().get(actual) == null
                    || resolver.getClassPool().get(className) == null;
        }

        @Override
        public void checkCast(ObjectInstance obj, String className)
        {
            if (!isInstanceOf(obj, className))
            {
                throw new ClassCastException("Cannot cast " + obj.getClassName() + " to " + className);
            }
        }

        @Override
        public MethodInfo getPendingInvoke()
        {
            return pendingInvoke;
        }

        @Override
        public FieldInfo getPendingFieldAccess()
        {
            return pendingFieldAccess;
        }

        @Override
        public String getPendingNewClass()
        {
            return pendingNewClass;
        }

        @Override
        public int[] getPendingArrayDimensions()
        {
            return pendingArrayDimensions;
        }

        @Override
        public void setPendingInvoke(MethodInfo methodInfo)
        {
            this.pendingInvoke = methodInfo;
        }

        @Override
        public void setPendingFieldAccess(FieldInfo fieldInfo)
        {
            this.pendingFieldAccess = fieldInfo;
        }

        @Override
        public void setPendingNewClass(String className)
        {
            this.pendingNewClass = className;
        }

        @Override
        public void setPendingArrayDimensions(int[] dimensions)
        {
            this.pendingArrayDimensions = dimensions;
        }

        @Override
        public void setBranchTarget(int target)
        {
            this.branchTarget = target;
        }

        @Override
        public int getBranchTarget()
        {
            return branchTarget;
        }

        @Override
        public void setPendingInvokeDynamic(InvokeDynamicInfo info)
        {
            this.pendingInvokeDynamic = info;
        }

        @Override
        public InvokeDynamicInfo getPendingInvokeDynamic()
        {
            return pendingInvokeDynamic;
        }

        @Override
        public void setPendingMethodHandle(MethodHandleInfo info)
        {
            this.pendingMethodHandle = info;
        }

        @Override
        public MethodHandleInfo getPendingMethodHandle()
        {
            return pendingMethodHandle;
        }

        @Override
        public void setPendingMethodType(MethodTypeInfo info)
        {
            this.pendingMethodType = info;
        }

        @Override
        public MethodTypeInfo getPendingMethodType()
        {
            return pendingMethodType;
        }

        @Override
        public void setPendingConstantDynamic(ConstantDynamicInfo info)
        {
            this.pendingConstantDynamic = info;
        }

        @Override
        public ConstantDynamicInfo getPendingConstantDynamic()
        {
            return pendingConstantDynamic;
        }
    }
}
