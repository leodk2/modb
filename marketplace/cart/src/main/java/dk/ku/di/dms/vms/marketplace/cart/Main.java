package dk.ku.di.dms.vms.marketplace.cart;

import dk.ku.di.dms.vms.marketplace.cart.infra.CartHttpHandler;
import dk.ku.di.dms.vms.marketplace.cart.repositories.ICartItemRepository;
import dk.ku.di.dms.vms.marketplace.common.Constants;
import dk.ku.di.dms.vms.modb.common.utils.ConfigUtils;
import dk.ku.di.dms.vms.sdk.embed.client.VmsApplication;
import dk.ku.di.dms.vms.sdk.embed.client.VmsApplicationBuilder;
import dk.ku.di.dms.vms.sdk.embed.client.VmsApplicationOptions;

import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

public final class Main {

    private static final System.Logger LOGGER = System.getLogger(Main.class.getName());

    public static void main(String[] ignoredArgs) throws Exception {
        Properties properties = ConfigUtils.loadProperties();
        VmsApplication vms = buildVms(properties);
        vms.start();
    }

    private static VmsApplication buildVms(Properties properties) throws Exception {
        VmsApplicationOptions options = VmsApplicationOptions.build(
                properties,
                "0.0.0.0",
                Constants.CART_VMS_PORT, new String[]{
                "dk.ku.di.dms.vms.marketplace.cart",
                "dk.ku.di.dms.vms.marketplace.common"
        });

        // TODO: These properties should be loaded from config file.
//        String cnnStr = "jdbc:postgresql://localhost:5432/postgres";
//        String cnnStr = "jdbc:postgresql://localhost:5432/testdb";
//        Properties props = new Properties();
//        props.setProperty("user", "shop");
//        props.setProperty("password", "shop");
//        props.setProperty("user", "daniel");
//        props.setProperty("password", "1234");

        VmsApplicationBuilder builder = new VmsApplicationBuilder();
        return builder
//                .addPostgresCheckpointing(cnnStr, props)
                .build(options, (x,z) -> new CartHttpHandler(x, (ICartItemRepository) z.apply("cart_items")));
    }

}
