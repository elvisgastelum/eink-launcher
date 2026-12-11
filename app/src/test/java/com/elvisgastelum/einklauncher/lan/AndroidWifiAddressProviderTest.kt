package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.capabilities
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.connect
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.network
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.restrictedWifiCapabilities
import java.net.Inet4Address
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidWifiAddressProviderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val provider = AndroidWifiAddressProvider(context)

    @Before
    fun noNetworks() = shadowOf(connectivity).clearAllNetworks()

    @Test
    fun bindsToTheWifiAddressAndNamesItsNetwork() {
        val wifi = network(300)
        connect(connectivity, wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI), "192.168.1.5")

        val binding = provider.wifiBinding()

        assertEquals(
            WifiBinding(
                InetAddress.getByName("192.168.1.5") as Inet4Address,
                wifi.toString(),
                prefixLength = 24,
                androidNetwork = wifi,
            ),
            binding,
        )
        assertEquals(binding?.address, provider.wifiAddress())
    }

    /** The Wi-Fi watch never hears about such a network, so sharing on it would never stop when it goes. */
    @Test
    fun neverBindsToARestrictedWifiNetwork() {
        connect(connectivity, network(301), restrictedWifiCapabilities(), "10.0.0.9")

        assertNull(provider.wifiBinding())
        assertNull(provider.wifiAddress())
    }

    @Test
    fun neverBindsToAVpnOrMobileData() {
        connect(
            connectivity,
            network(302),
            capabilities(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_VPN),
            "10.8.0.2",
        )
        connect(connectivity, network(303), capabilities(NetworkCapabilities.TRANSPORT_CELLULAR), "100.64.0.7")

        assertNull(provider.wifiBinding())
    }
}
