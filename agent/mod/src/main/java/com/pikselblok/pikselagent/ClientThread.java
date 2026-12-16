package com.pikselblok.pikselagent;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/** Hops game reads and writes onto the client (render) thread and waits for the answer. */
public final class ClientThread {
    private static final long TIMEOUT_SECONDS = 10;

    private ClientThread() {}

    public static <T> T call(Supplier<T> action) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            return action.get();
        }
        return await(minecraft.submit(action));
    }

    public static <T> T await(CompletableFuture<T> future) {
        try {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", exception);
        } catch (TimeoutException exception) {
            throw new IllegalStateException("client thread did not answer in time", exception);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(String.valueOf(exception.getCause()), exception.getCause());
        }
    }
}
