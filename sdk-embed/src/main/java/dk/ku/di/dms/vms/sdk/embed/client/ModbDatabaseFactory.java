package dk.ku.di.dms.vms.sdk.embed.client;

import dk.ku.di.dms.vms.modb.common.transaction.ITransactionManager;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.transaction.OperationalAPI;
import dk.ku.di.dms.vms.modb.transaction.TransactionManager;

import java.util.Map;

public class ModbDatabaseFactory implements IDatabaseFactory {
    private TransactionManager transactionManager;
    @Override
    public ITransactionManager buildTransactionManager(Map<String, Table> catalog) {
        this.buildModbTransactionManager(catalog);
        return this.transactionManager;
    }

    @Override
    public OperationalAPI buildOperationalAPI(Map<String, Table> catalog) {
        this.buildModbTransactionManager(catalog);
        return this.transactionManager;
    }
    private void buildModbTransactionManager(Map<String, Table> catalog){
        if (this.transactionManager == null){
            this.transactionManager = new TransactionManager(catalog);
        }
    }
}
