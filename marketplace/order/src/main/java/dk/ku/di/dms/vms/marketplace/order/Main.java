package dk.ku.di.dms.vms.marketplace.order;

import dk.ku.di.dms.vms.marketplace.common.Constants;
import dk.ku.di.dms.vms.sdk.embed.client.DefaultHttpHandler;
import dk.ku.di.dms.vms.sdk.embed.client.VmsApplication;
import dk.ku.di.dms.vms.sdk.embed.client.VmsApplicationBuilder;
import dk.ku.di.dms.vms.sdk.embed.client.VmsApplicationOptions;

import java.util.Properties;

public final class Main {

    public static void main(String[] args) throws Exception {
        VmsApplicationOptions options = VmsApplicationOptions.build(
                "0.0.0.0",
                Constants.ORDER_VMS_PORT, new String[]{
                "dk.ku.di.dms.vms.marketplace.order",
                "dk.ku.di.dms.vms.marketplace.common"
        });
        var builder = new VmsApplicationBuilder();
//        String cnnStr = "jdbc:postgresql://localhost:5432/postgres";
//        Properties props = new Properties();
//        props.setProperty("user", "shop");
//        props.setProperty("password", "shop");
//        builder.addPostgresCheckpointing(cnnStr, props);
        VmsApplication vms = builder.build(options, (x, ignored) -> new DefaultHttpHandler(x));
        vms.start();
    }

}