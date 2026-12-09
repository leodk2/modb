package dk.ku.di.dms.vms.extensions.postgres.transaction;

import dk.ku.di.dms.vms.extensions.postgres.PostgresClient;
import dk.ku.di.dms.vms.modb.api.query.clause.WhereClauseElement;
import dk.ku.di.dms.vms.modb.api.query.statement.IStatement;
import dk.ku.di.dms.vms.modb.api.query.statement.SelectStatement;
import dk.ku.di.dms.vms.modb.common.memory.MemoryRefNode;
import dk.ku.di.dms.vms.modb.common.transaction.*;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.query.analyzer.Analyzer;
import dk.ku.di.dms.vms.modb.query.analyzer.exception.AnalyzerException;
import dk.ku.di.dms.vms.modb.query.planner.SimplePlanner;
import dk.ku.di.dms.vms.modb.transaction.*;
import dk.ku.di.dms.vms.modb.transaction.multiversion.index.PrimaryIndex;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PostgresTransactionManager implements ITransactionManager, OperationalAPI {
    private final TransactionManager transactionManager;

    public PostgresTransactionManager(TransactionManager tm) {
        this.transactionManager = tm;
    }

    @Override
    public ITransactionContext beginTransaction(long tid, int identifier, long lastTid, boolean readOnly) {
        return this.transactionManager.beginTransaction(tid,identifier,lastTid,readOnly);
    }

    @Override
    public void commit() {
        this.transactionManager.commit();
    }

    @Override
    public void checkpoint(long maxTid) {
        this.transactionManager.checkpoint(maxTid);
    }

    @Override
    public void cleanup(long maxTid) {
        this.transactionManager.cleanup(maxTid);
    }

    @Override
    public void reset() {
        this.transactionManager.reset();
    }

    @Override
    public void deleteByKey(Table table, Object[] valuesOfKey) {
        this.transactionManager.deleteByKey(table, valuesOfKey);
    }

    @Override
    public boolean exists(PrimaryIndex primaryKeyIndex, Object[] valuesOfKey) {
        return this.transactionManager.exists(primaryKeyIndex, valuesOfKey);
    }

    @Override
    public Object[] lookupByKey(PrimaryIndex primaryKeyIndex, Object[] valuesOfKey) {
        return this.transactionManager.lookupByKey(primaryKeyIndex, valuesOfKey);
    }

    @Override
    public void delete(Table table, Object[] values) {
        this.transactionManager.delete(table, values);
    }

    @Override
    public void upsert(Table table, Object[] values) {
        this.transactionManager.upsert(table, values);
    }

    @Override
    public void update(Table table, Object[] values) {
        this.transactionManager.update(table, values);
    }

    @Override
    public void insert(Table table, Object[] values) {
        this.transactionManager.insert(table, values);
    }

    @Override
    public Object[] insertAndGet(Table table, Object[] values) {
        return this.transactionManager.insertAndGet(table, values);
    }

    @Override
    public void issue(Table table, IStatement arg) throws AnalyzerException {
        this.transactionManager.issue(table, arg);
    }

    @Override
    public MemoryRefNode fetchMemoryReference(Table table, SelectStatement selectStatement) {
        return this.transactionManager.fetchMemoryReference(table, selectStatement);
    }

    @Override
    public List<Object[]> fetch(Table table, SelectStatement selectStatement) {
        return this.transactionManager.fetch(table, selectStatement);
    }

    @Override
    public List<Object[]> fetch(Table table, SelectStatement selectStatement, List<WhereClauseElement> whereClauseElements) {
        return this.transactionManager.fetch(table, selectStatement, whereClauseElements);
    }

    @Override
    public void updateAll(Table table, List<Object[]> parsedEntities) {
        this.transactionManager.updateAll(table, parsedEntities);
    }

    @Override
    public void deleteAll(Table table, List<Object[]> parsedEntities) {
        this.transactionManager.deleteAll(table, parsedEntities);
    }

    @Override
    public void insertAll(Table table, List<Object[]> parsedEntities) {
        this.transactionManager.insertAll(table, parsedEntities);
    }

    @Override
    public List<Object[]> getAll(Table table) {
        return this.transactionManager.getAll(table);
    }
}
