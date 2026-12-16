package interpreter.controller;

import interpreter.exceptions.MyException;
import interpreter.model.PrgState;
import interpreter.model.value.RefValue;
import interpreter.model.value.IValue;
import interpreter.repository.IRepository;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

public class Controller {
    private final IRepository repository;
    private ExecutorService executor;
    private boolean displayFlag = false;

    public Controller(IRepository repository) {
        this.repository = repository;
    }
    public Controller(IRepository repository, boolean displayFlag) {
        this.repository = repository;
        this.displayFlag = displayFlag;
    }

    public void setDisplayFlag(boolean displayFlag) {
        this.displayFlag = displayFlag;
    }

    public List<PrgState> removeCompletedPrg(List<PrgState> inPrgList) {
        return inPrgList.stream()
                .filter(PrgState::isNotCompleted)
                .collect(Collectors.toList());
    }

    public void oneStepForAllPrg(List<PrgState> prgList) throws MyException {
        for (PrgState prg : prgList) {
            repository.logPrgStateExec(prg);
            if (displayFlag) {
                System.out.println(prg);
            }
        }

        List<Callable<Optional<PrgState>>> callList = prgList.stream()
                .map((PrgState p) -> (Callable<Optional<PrgState>>) (p::oneStep))
                .toList();

        try {
            List<PrgState> newPrgList = executor.invokeAll(callList).stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new RuntimeException(new MyException("Execution interrupted: " + e.getMessage()));
                        } catch (ExecutionException e) {
                            Throwable cause = e.getCause();
                            if (cause instanceof MyException myEx) {
                                throw new RuntimeException(myEx);
                            }
                            throw new RuntimeException(new MyException("Execution failed: " + cause.getMessage()));
                        }
                    })
                    .flatMap(Optional::stream)
                    .toList();

            prgList.addAll(newPrgList);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MyException("Executor interrupted: " + e.getMessage());
        } catch (RuntimeException e) {
            if (e.getCause() instanceof MyException myEx) {
                throw myEx;
            }
            throw e;
        }

        for (PrgState prg : prgList) {
            repository.logPrgStateExec(prg);
            if (displayFlag) {
                System.out.println(prg);
            }
        }

        repository.setPrgList(prgList);
    }

    public void allStep() throws MyException {
        executor = Executors.newFixedThreadPool(2);
        List<PrgState> prgList = removeCompletedPrg(repository.getPrgList());

        try {
            while (!prgList.isEmpty()) {
                conservativeGarbageCollector(prgList);
                oneStepForAllPrg(prgList);
                prgList = removeCompletedPrg(repository.getPrgList());
            }
        } finally {
            executor.shutdownNow();
        }

        repository.setPrgList(prgList);
    }

    private void conservativeGarbageCollector(List<PrgState> prgList) {
        if (prgList.isEmpty()) {
            return;
        }
        var heap = prgList.getFirst().getHeap();
        Map<Integer, IValue> heapContent = heap.getContent();

        Set<Integer> allSymTableAddresses = prgList.stream()
                .flatMap(p -> getAddrFromSymTable(p.getSymTable().toMap().values()).stream())
                .collect(Collectors.toSet());

        Set<Integer> reachableAddresses = getReachableAddresses(allSymTableAddresses, heapContent);
        heap.setContent(safeGarbageCollector(reachableAddresses, heapContent));
    }

    private Set<Integer> getAddrFromSymTable(Collection<IValue> symTableValues) {
        return symTableValues.stream()
                .filter(v -> v instanceof RefValue)
                .map(v -> ((RefValue) v).address())
                .collect(Collectors.toSet());
    }

    private Set<Integer> getReachableAddresses(Set<Integer> rootAddresses, Map<Integer, IValue> heap) {
        Set<Integer> reachable = new HashSet<>(rootAddresses);
        boolean added;
        do {
            added = false;
            for (Integer addr : Set.copyOf(reachable)) {
                IValue val = heap.get(addr);
                if (val instanceof RefValue refVal && reachable.add(refVal.address())) {
                    added = true;
                }
            }
        } while (added);
        return reachable;
    }

    private Map<Integer, IValue> safeGarbageCollector(Set<Integer> reachableAddresses, Map<Integer, IValue> heap) {
        return heap.entrySet().stream()
                .filter(e -> reachableAddresses.contains(e.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
