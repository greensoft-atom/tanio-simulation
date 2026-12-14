public static class ServerInfo
{
	public class Server
	{
		public string Host_TCP;

		public int Port_TCP;

		public string Host_UDP;

		public int Port_UDP;

		public Server(string Host_TCP, int Port_TCP, string Host_UDP, int Port_UDP)
		{
			this.Host_TCP = Host_TCP;
			this.Port_TCP = Port_TCP;
			this.Host_UDP = Host_UDP;
			this.Port_UDP = Port_UDP;
		}
	}

	private const string Host_TCP_USA = "node17073-rappidstudios-usa.mircloud.us";

	private const int Port_TCP_USA = 11043;

	private const string Host_UDP_USA = "node17073-rappidstudios-usa.mircloud.us";

	private const int Port_UDP_USA = 11044;

	private const string Host_TCP_EU = "node17200-rappidstudios-eu.mircloud.host";

	private const int Port_TCP_EU = 11018;

	private const string Host_UDP_EU = "node17200-rappidstudios-eu.mircloud.host";

	private const int Port_UDP_EU = 11024;

	private const string Host_TCP_TEST = "node17477-rappidstudios-test2.mircloud.host";

	private const int Port_TCP_TEST = 11045;

	private const string Host_UDP_TEST = "node17477-rappidstudios-test2.mircloud.host";

	private const int Port_UDP_TEST = 11036;

	private const string Host_TCP_Local = "127.0.0.1";

	private const int Port_TCP_Local = 9933;

	private const string Host_UDP_Local = "127.0.0.1";

	private const int Port_UDP_Local = 9933;

	public static Server SERVER_USA = new Server("node17073-rappidstudios-usa.mircloud.us", 11043, "node17073-rappidstudios-usa.mircloud.us", 11044);

	public static Server SERVER_EU = new Server("node17200-rappidstudios-eu.mircloud.host", 11018, "node17200-rappidstudios-eu.mircloud.host", 11024);

	public static Server SERVER_LOCAL = new Server("127.0.0.1", 9933, "127.0.0.1", 9933);

	public static Server SERVER_TEST = new Server("node17477-rappidstudios-test2.mircloud.host", 11045, "node17477-rappidstudios-test2.mircloud.host", 11036);
}
