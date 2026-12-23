package dk.ku.di.dms.vms.sdk.embed.client;

import dk.ku.di.dms.vms.modb.common.transaction.ITransactionManager;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.transaction.OperationalAPI;

import java.util.Map;

public interface IDatabaseFactory {
    ITransactionManager buildTransactionManager(Map<String, Table> catalog);
    OperationalAPI buildOperationalAPI(Map<String, Table> catalog);

}
