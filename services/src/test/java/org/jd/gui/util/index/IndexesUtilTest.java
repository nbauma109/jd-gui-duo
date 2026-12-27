/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.index;

import org.jd.gui.api.model.Container;
import org.jd.gui.api.model.Indexes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

import static org.assertj.core.api.Assertions.assertThat;

/** The lookups in the indexes of the open files, which are built in the background. */
class IndexesUtilTest {

    private final Container.Entry entry = (Container.Entry) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[] {Container.Entry.class}, (proxy, method, args) -> "equals".equals(method.getName()) ? proxy == args[0] : null);

    /** Finished indexes, not finished ones and ones whose indexing failed. */
    private List<Future<Indexes>> indexes() {
        Indexes types = name -> "typeDeclarations".equals(name) ? Map.of("demo/A", List.of(entry)) : null;
        return List.of(new CompletableFuture<>(), CompletableFuture.completedFuture(types),
                CompletableFuture.failedFuture(new IllegalStateException("indexing failed")));
    }

    @Test
    void aTypeIsFoundInTheFinishedIndexes() {
        assertThat(IndexesUtil.containsInternalTypeName(indexes(), "demo/A")).isTrue();
        assertThat(IndexesUtil.findInternalTypeName(indexes(), "demo/A")).containsExactly(entry);
    }

    @Test
    void anUnknownTypeOrIndexFindsNothing() {
        assertThat(IndexesUtil.containsInternalTypeName(indexes(), "demo/B")).isFalse();
        assertThat(IndexesUtil.findInternalTypeName(indexes(), "demo/B")).isEmpty();
        assertThat(IndexesUtil.contains(indexes(), "strings", "demo/A")).isFalse();
        assertThat(IndexesUtil.find(indexes(), "strings", "demo/A")).isEmpty();
    }

    @Test
    void anInterruptedLookupKeepsTheThreadInterrupted() {
        Future<Indexes> interrupted = new FutureTask<>(() -> null) {
            @Override
            public boolean isDone() {
                return true;
            }

            @Override
            public Indexes get() throws InterruptedException {
                throw new InterruptedException();
            }
        };

        assertThat(IndexesUtil.contains(List.of(interrupted), "typeDeclarations", "demo/A")).isFalse();
        assertThat(Thread.interrupted()).isTrue();
        assertThat(IndexesUtil.find(List.of(interrupted), "typeDeclarations", "demo/A")).isEmpty();
        assertThat(Thread.interrupted()).isTrue();
    }
}
