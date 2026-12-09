package dk.ku.di.dms.vms.sdk.embed.client;

import dk.ku.di.dms.vms.modb.common.transaction.ITransactionManager;
import dk.ku.di.dms.vms.modb.definition.Schema;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.sdk.core.channel.IVmsInternalChannels;
import dk.ku.di.dms.vms.sdk.core.metadata.VmsRuntimeMetadata;
import dk.ku.di.dms.vms.sdk.core.scheduler.VmsTransactionScheduler;
import dk.ku.di.dms.vms.sdk.embed.handler.VmsEventHandler;

import java.util.Map;

/**
 * Starting point for initializing the VMS application runtime
 */
public final class VmsApplication {

    private final String name;

    private final VmsRuntimeMetadata vmsRuntimeMetadata;

    private final Map<String, Table> catalog;

    private final VmsEventHandler eventHandler;

    private final ITransactionManager transactionManager;

    private final VmsTransactionScheduler transactionScheduler;

    private final IVmsInternalChannels internalChannels;

    VmsApplication(String name,
                   VmsRuntimeMetadata vmsRuntimeMetadata,
                   Map<String, Table> catalog,
                   VmsEventHandler eventHandler,
                   ITransactionManager transactionManager,
                   VmsTransactionScheduler transactionScheduler,
                   IVmsInternalChannels internalChannels) {
        this.name = name;
        this.vmsRuntimeMetadata = vmsRuntimeMetadata;
        this.catalog = catalog;
        this.eventHandler = eventHandler;
        this.transactionManager = transactionManager;
        this.transactionScheduler = transactionScheduler;
        this.internalChannels = internalChannels;
    }

    /**
     * This method setups the VMS TCP socket accept and the scheduler thread
     */
    public void start(){
        this.eventHandler.run();
        Thread.ofPlatform().name("vms-transaction-scheduler-"+this.name)
                .inheritInheritableThreadLocals(false)
                .start(this.transactionScheduler);
    }

    public void close(){
        this.eventHandler.close();
        this.transactionScheduler.stop();
    }

    public IVmsInternalChannels internalChannels() {
        return this.internalChannels;
    }

    public Table getTable(String table){
        return this.catalog.get(table);
    }

    public Object getRepositoryProxy(String table){
        return this.vmsRuntimeMetadata.repositoryProxyMap().get(table);
    }

    public long lastTidFinished() {
        return this.transactionScheduler.lastTidFinished();
    }

    @SuppressWarnings("unchecked")
    public <T> T getService(String name) {
        return (T) this.vmsRuntimeMetadata.loadedVmsInstances().get(name);
    }

    public ITransactionManager getTransactionManager() {
        return this.transactionManager;
    }

    public Schema getSchema(String table){
        return this.catalog.get(table).schema();
    }

}
