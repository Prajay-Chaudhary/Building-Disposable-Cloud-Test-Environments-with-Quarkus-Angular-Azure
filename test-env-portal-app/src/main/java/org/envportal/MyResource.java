package org.envportal;

import com.azure.core.http.policy.HttpLogDetailLevel;
import com.azure.core.management.AzureEnvironment;
import com.azure.core.management.profile.AzureProfile;
import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.resourcemanager.AzureResourceManager;
import com.azure.resourcemanager.compute.models.VirtualMachine;
import com.azure.resourcemanager.compute.models.KnownLinuxVirtualMachineImage;
import com.azure.resourcemanager.compute.models.KnownWindowsVirtualMachineImage;
import com.azure.resourcemanager.compute.models.VirtualMachineSizeTypes;
import com.azure.resourcemanager.resources.models.ResourceGroup;
import com.azure.core.management.Region;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import java.util.Map;

@Path("/")
public class MyResource extends PanacheEntity {

  private final String subscriptionId;
  private final String clientId;
  private final String clientSecret;
  private final String tenantId;

  public MyResource() {
    // Retrieve Azure credentials from environment variables
    Map<String, String> env = System.getenv();
    this.subscriptionId = env.get("AZURE_SUBSCRIPTION_ID");
    this.clientId = env.get("AZURE_CLIENT_ID");
    this.clientSecret = env.get("AZURE_CLIENT_SECRET");
    this.tenantId = env.get("AZURE_TENANT_ID");
  }

  @POST
  @Path("/test-linux")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  @RolesAllowed("Multiple OS Access")
  @Transactional
  public Response testOnLinux() {
    try {
      // Initialize AzureResourceManager with credentials
      AzureResourceManager azureResourceManager = createAzureResourceManager();

      // Create resource group
      ResourceGroup resourceGroup = azureResourceManager.resourceGroups().define("linuxVmResourceGroup")
          .withRegion(Region.FRANCE_CENTRAL)
          .create();

      // Create Linux virtual machine
      VirtualMachine linuxVirtualMachine = azureResourceManager.virtualMachines().define("testLinuxVM")
          .withRegion(Region.FRANCE_CENTRAL)
          .withExistingResourceGroup(resourceGroup)
          .withNewPrimaryNetwork("10.0.0.0/24")
          .withPrimaryPrivateIPAddressDynamic()
          .withNewPrimaryPublicIPAddress("myLinuxPublicIP")
          .withPopularLinuxImage(KnownLinuxVirtualMachineImage.UBUNTU_SERVER_18_04_LTS)
          .withRootUsername("azureuser")
          .withSsh(
              "your_sshKey_here")
          .withSize(VirtualMachineSizeTypes.STANDARD_D3_V2)
          .create();

      // Schedule the deletion of the entire resource group after 10 minutes
      scheduleDeletion(resourceGroup.name());

      return Response.ok().build();
    } catch (Exception e) {
      e.printStackTrace();
      return Response.serverError().entity("An error occurred").build();
    }
  }

  @POST
  @Path("/test-windows")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  @RolesAllowed({ "Multiple OS Access", "Single Machine Access" })
  public Response testOnWindows() {
    try {
      // Initialize AzureResourceManager with credentials
      AzureResourceManager azureResourceManager = createAzureResourceManager();

      // Create resource group
      ResourceGroup resourceGroup = azureResourceManager.resourceGroups().define("windowsVmResourceGroup")
          .withRegion(Region.FRANCE_CENTRAL)
          .create();

      // Create Windows VM
      VirtualMachine windowsVm = azureResourceManager.virtualMachines().define("testWindowsVM")
          .withRegion(Region.FRANCE_CENTRAL)
          .withExistingResourceGroup(resourceGroup)
          .withNewPrimaryNetwork("10.0.0.0/24")
          .withPrimaryPrivateIPAddressDynamic()
          .withNewPrimaryPublicIPAddress("myWPublicIP")
          .withPopularWindowsImage(KnownWindowsVirtualMachineImage.WINDOWS_SERVER_2019_DATACENTER)
          .withAdminUsername("azureuser")
          .withAdminPassword("YourPassword123!") // Change this to your desired password
          .withSize(VirtualMachineSizeTypes.STANDARD_D3_V2)
          .create();

      // Schedule the deletion of the entire resource group after 10 minutes
      scheduleDeletion(resourceGroup.name());

      return Response.ok().build();
    } catch (Exception e) {
      e.printStackTrace();
      return Response.serverError().entity("An error occurred").build();
    }
  }

  // Method to create AzureResourceManager instance with credentials
  private AzureResourceManager createAzureResourceManager() {
    return AzureResourceManager.configure()
        .withLogLevel(HttpLogDetailLevel.BASIC)
        .authenticate(new DefaultAzureCredentialBuilder().build(), new AzureProfile(AzureEnvironment.AZURE))
        .withSubscription(this.subscriptionId);
  }

  // Method to schedule the deletion of a resource group after 10 minutes
  private void scheduleDeletion(String resourceGroupName) {
    ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    LocalDateTime deletionTime = LocalDateTime.now().plusMinutes(10);
    long delay = LocalDateTime.now().until(deletionTime, ChronoUnit.SECONDS);
    System.out.println("Scheduled deletion of resource group " +
        resourceGroupName + " at " +
        executor.schedule(() -> {
          try {
            // Initialize AzureResourceManager with credentials
            AzureResourceManager azureResourceManager = createAzureResourceManager();

            // Delete resource group
            azureResourceManager.resourceGroups().beginDeleteByName(resourceGroupName);
            System.out.println("Resource group deleted successfully.");
          } catch (Exception e) {
            e.printStackTrace();
          }
        }, delay, TimeUnit.SECONDS));
  }
}
