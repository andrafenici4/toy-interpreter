package interpreter;

import interpreter.controller.Controller;
import interpreter.model.PrgState;
import interpreter.model.exp.ReadHeapExp;
import interpreter.model.exp.ValueExp;
import interpreter.model.exp.VarExp;
import interpreter.model.stmt.AssignStmt;
import interpreter.model.stmt.CompStmt;
import interpreter.model.stmt.ForkStmt;
import interpreter.model.stmt.IStmt;
import interpreter.model.stmt.NewStmt;
import interpreter.model.stmt.NopStmt;
import interpreter.model.stmt.PrintStmt;
import interpreter.model.stmt.VarDeclStmt;
import interpreter.model.stmt.WriteHeapStmt;
import interpreter.model.type.IntType;
import interpreter.model.type.RefType;
import interpreter.model.value.IValue;
import interpreter.model.value.IntValue;
import interpreter.repository.Repository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConcurrencyTest {

    @TempDir
    Path tempDir;

    @Test
    void forkSharesHeapAndOutButClonesSymTable() throws Exception {
        // int v; Ref int a; v=10; new(a,22);
        // fork(wH(a,30); v=32; print(v); print(rH(a)));
        // print(v); print(rH(a))
        IStmt program = new CompStmt(
                new VarDeclStmt("v", new IntType()),
                new CompStmt(
                        new VarDeclStmt("a", new RefType(new IntType())),
                        new CompStmt(
                                new AssignStmt("v", new ValueExp(new IntValue(10))),
                                new CompStmt(
                                        new NewStmt("a", new ValueExp(new IntValue(22))),
                                        new CompStmt(
                                                new ForkStmt(
                                                        new CompStmt(
                                                                new WriteHeapStmt("a", new ValueExp(new IntValue(30))),
                                                                new CompStmt(
                                                                        new AssignStmt("v", new ValueExp(new IntValue(32))),
                                                                        new CompStmt(
                                                                                new PrintStmt(new VarExp("v")),
                                                                                new PrintStmt(new ReadHeapExp(new VarExp("a")))
                                                                        )
                                                                )
                                                        )
                                                ),
                                                new CompStmt(
                                                        new PrintStmt(new VarExp("v")),
                                                        new PrintStmt(new ReadHeapExp(new VarExp("a")))
                                                )
                                        )
                                )
                        )
                )
        );

        PrgState initial = PrgState.of(program);
        String logPath = tempDir.resolve("fork_test.txt").toString();
        Repository repo = new Repository(initial, logPath);
        Controller controller = new Controller(repo);

        controller.allStep();

        // Both threads must finish
        assertTrue(repo.getPrgList().isEmpty());

        // Parent's v stayed 10 (cloned SymTable), while shared heap cell at address 1 became 30
        assertEquals(new IntValue(10), initial.getSymTable().lookup("v"));
        assertEquals(new IntValue(30), initial.getHeap().get(1));

        // Out has 4 printed values: parent prints (10, 30) and child prints (32, 30)
        List<IValue> outValues = initial.getOut().toList();
        assertEquals(4, outValues.size());
        assertTrue(outValues.containsAll(List.of(
                new IntValue(10),
                new IntValue(30),
                new IntValue(32)
        )));
    }

    @Test
    void conservativeGarbageCollectorPreservesChildReferences() throws Exception {
        // Parent allocates Ref int a; forks child that reads rH(a); parent drops its own reference
        // int v; Ref int a; new(a, 99);
        // fork(nop; nop; print(rH(a)));
        // a = ... (parent keeps or uses separate ref while child still needs address 1)
        IStmt program = new CompStmt(
                new VarDeclStmt("a", new RefType(new IntType())),
                new CompStmt(
                        new NewStmt("a", new ValueExp(new IntValue(99))),
                        new CompStmt(
                                new ForkStmt(
                                        new CompStmt(
                                                new NopStmt(),
                                                new CompStmt(
                                                        new NopStmt(),
                                                        new PrintStmt(new ReadHeapExp(new VarExp("a")))
                                                )
                                        )
                                ),
                                // Overwrite 'a' in parent with a new allocation so address 1 is only referenced by child
                                new NewStmt("a", new ValueExp(new IntValue(55)))
                        )
                )
        );

        PrgState initial = PrgState.of(program);
        String logPath = tempDir.resolve("gc_fork_test.txt").toString();
        Repository repo = new Repository(initial, logPath);
        Controller controller = new Controller(repo);

        controller.allStep();

        assertEquals(List.of(new IntValue(99)), initial.getOut().toList());
    }

    @Test
    void prgStateIdsAreUniqueAndMonotonicallyIncreasing() {
        PrgState p1 = PrgState.of(new NopStmt());
        PrgState p2 = PrgState.of(new NopStmt());
        assertTrue(p2.getId() > p1.getId());
    }
}
