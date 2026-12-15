package dk.ku.di.dms.vms.sdk.embed.client;

import dk.ku.di.dms.vms.extensions.postgres.PostgresClient;
import dk.ku.di.dms.vms.extensions.postgres.transaction.PostgresTransactionManager;
import dk.ku.di.dms.vms.modb.api.annotations.Microservice;
import dk.ku.di.dms.vms.modb.common.schema.VmsDataModel;
import dk.ku.di.dms.vms.modb.common.schema.network.node.VmsNode;
import dk.ku.di.dms.vms.modb.common.serdes.IVmsSerdesProxy;
import dk.ku.di.dms.vms.modb.common.serdes.VmsSerdesProxyBuilder;
import dk.ku.di.dms.vms.modb.common.transaction.ITransactionManager;
import dk.ku.di.dms.vms.modb.common.utils.ConfigUtils;
import dk.ku.di.dms.vms.modb.definition.Table;
import dk.ku.di.dms.vms.modb.transaction.OperationalAPI;
import dk.ku.di.dms.vms.modb.transaction.TransactionManager;
import dk.ku.di.dms.vms.sdk.core.metadata.VmsMetadataLoader;
import dk.ku.di.dms.vms.sdk.core.metadata.VmsRuntimeMetadata;
import dk.ku.di.dms.vms.sdk.core.scheduler.VmsTransactionScheduler;
import dk.ku.di.dms.vms.sdk.embed.channel.VmsEmbedInternalChannels;
import dk.ku.di.dms.vms.sdk.embed.handler.VmsEventHandler;
import dk.ku.di.dms.vms.sdk.embed.metadata.EmbedMetadataLoader;
import dk.ku.di.dms.vms.web_common.IHttpHandler;
import org.reflections.Reflections;

import javax.persistence.Entity;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public class VmsApplicationBuilder {
    private boolean isPostgresCheckpointing;
    private Properties postgresProperties;
    private String cnnStr;

    private static final System.Logger logger = System.getLogger(VmsApplicationBuilder.class.getName());
    // TODO maybe change properties to options class
    public VmsApplicationBuilder addPostgresCheckpointing(String cnnStr, Properties postgresProperties) {
        this.isPostgresCheckpointing = true;
        this.postgresProperties = postgresProperties;
        this.cnnStr = cnnStr;
        return this;
    }

    public VmsApplication build(VmsApplicationOptions options) throws Exception {
        return build(options, (ignored1, ignored2) -> IHttpHandler.DEFAULT);
    }

    public VmsApplication build(VmsApplicationOptions options, HttpHandlerBuilder httpHandlerBuilder) throws Exception {
        // find out which module is this build called from
        String packageName = ConfigUtils.getCallerPackage();

        if (packageName == null) throw new IllegalStateException("Cannot identify package.");

        Reflections reflections = VmsMetadataLoader.configureReflections(options.packages());

        Set<Class<?>> vmsClasses = reflections.getTypesAnnotatedWith(Microservice.class);
        Set<Class<?>> entityClasses = reflections.getTypesAnnotatedWith(Entity.class);
        if (vmsClasses.isEmpty())
            throw new IllegalStateException("No classes annotated with @Microservice in this application.");

        Set<Class<?>> filteredVmsClazz = vmsClasses.stream()
                .filter(clazz -> clazz.getPackageName().equals(packageName))
                .collect(Collectors.toSet());

        Map<Class<?>, String> entityToTableNameMap = VmsMetadataLoader.loadVmsTableNames(reflections);
        entityToTableNameMap.entrySet().removeIf(entry -> !entry.getKey().getPackageName().contains(packageName));
        Map<Class<?>, String> entityToVirtualMicroservice = VmsMetadataLoader.mapEntitiesToVirtualMicroservice(filteredVmsClazz, entityToTableNameMap);
        Map<String, VmsDataModel> vmsDataModelMap = VmsMetadataLoader.buildVmsDataModel(entityToVirtualMicroservice, entityToTableNameMap);

        boolean isCheckpointing = options.isCheckpointing();
        boolean isTruncating = options.isTruncating();
        if (!isCheckpointing) {
            String checkpointingStr = System.getProperty("checkpointing");
            if (Boolean.parseBoolean(checkpointingStr)) {
                isCheckpointing = true;
            }
        }

        // just pick the first as vms identifier (to store data in disk folder)
        String vmsName = filteredVmsClazz.stream().findFirst().get().getAnnotation(Microservice.class).value();

        // load catalog so we can pass the table instance to proxy repository
        Map<String, Table> catalog = EmbedMetadataLoader.loadCatalog(vmsName, vmsDataModelMap, entityToTableNameMap, isCheckpointing, isTruncating, options.getMaxRecords());


        ITransactionManager transactionManager;
        OperationalAPI operationalAPI;
        if (isPostgresCheckpointing) {
            new TransactionManager(catalog);
            PostgresClient pgClient = new PostgresClient(this.cnnStr, this.postgresProperties);

            // operational API and checkpoint API
            PostgresTransactionManager pgtm = new PostgresTransactionManager(new TransactionManager(catalog), pgClient);
            transactionManager = pgtm;
            operationalAPI = pgtm;
            // TODO this should be moved to a builder class specific for postgres
            for (var entity : entityToTableNameMap.keySet()){
                var status = pgClient.createTable(entity);
                if (!status){
                    // TODO What should be done when the table couldn't be built?
                    // Should it depend on the specific status code?
                    // Like, if the columns are the same, it should be fine?
//                    throw new RuntimeException("Could not create table " + entity.getName());
                    logger.log(System.Logger.Level.ERROR, "Could not create table " + entity.getName());
                }
            }
        } else {
            TransactionManager tm = new TransactionManager(catalog);
            transactionManager = tm;
            operationalAPI = tm;
        }



        Map<String, Object> tableToRepositoryMap = EmbedMetadataLoader.loadRepositoryClasses(filteredVmsClazz, entityToTableNameMap, catalog, operationalAPI); //operationalAPI and transactionmManager point to the same object.
        Map<String, List<Object>> vmsToRepositoriesMap = EmbedMetadataLoader.mapRepositoriesToVms(filteredVmsClazz, entityToTableNameMap, tableToRepositoryMap);

        VmsRuntimeMetadata vmsMetadata = VmsMetadataLoader.load(
                reflections,
                packageName,
                filteredVmsClazz,
                vmsDataModelMap,
                vmsToRepositoriesMap,
                tableToRepositoryMap
        );

        IVmsSerdesProxy serdes = VmsSerdesProxyBuilder.build();

        // ideally lastTid and lastBatch must be read from the storage
        VmsNode vmsIdentifier = new VmsNode(
                options.host(), options.port(), vmsName,
                0, 0, 0,
                vmsMetadata.dataModel(),
                vmsMetadata.inputEventSchema(),
                vmsMetadata.outputEventSchema());

        IHttpHandler httpHandler = httpHandlerBuilder.build(transactionManager, tableToRepositoryMap::get);

        VmsEmbedInternalChannels vmsInternalPubSubService = new VmsEmbedInternalChannels();

        VmsEventHandler eventHandler = VmsEventHandler.build(vmsIdentifier, transactionManager, vmsInternalPubSubService, vmsMetadata, options, httpHandler, serdes);

        VmsTransactionScheduler transactionScheduler = VmsTransactionScheduler.build(
                vmsName,
                vmsInternalPubSubService.transactionInputQueue(),
                vmsMetadata.queueToVmsTransactionMap(),
                transactionManager,
                eventHandler::processOutputEvent,
                options.vmsThreadPoolSize());

        return new VmsApplication(vmsName, vmsMetadata, catalog, eventHandler, transactionManager, transactionScheduler, vmsInternalPubSubService);
    }

}
