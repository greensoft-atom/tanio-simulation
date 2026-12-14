using System.Collections.Generic;
using Sfs2X;
using Sfs2X.Core;
using Sfs2X.Entities;
using Sfs2X.Entities.Data;
using Sfs2X.Requests;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.UI;

public class ConnectionScreen : MonoBehaviour
{
	[Header("MULTIPLAYER")]
	public ServerRegion region = ServerRegion.EU;

	public string version;

	[Header("REFERENCES")]
	public PackagesManager packagesManager;

	public GameUi_Manager gameUi_Manager;

	public InputField input;

	[Header("SERVER DEBUG")]
	public bool isTestServer;

	public bool isTestRoom;

	public bool isLocal;

	private string username = string.Empty;

	private string zoneName = "Diep";

	private SmartFox sfs;

	private BaseEvent baseEvent;

	public bool abort;

	private bool udpInit;

	private bool waitingForUDP;

	private void Update()
	{
		if (sfs != null)
		{
			sfs.ProcessEvents();
		}
	}

	private void OnApplicationQuit()
	{
		NetworkUtils.Disconnect();
	}

	private void Init()
	{
		udpInit = false;
		waitingForUDP = false;
		username = input.text;
		if (username == string.Empty)
		{
			username = "War.io";
		}
		PlayerPrefs_Saves.SavePlayer_Name(username);
		PlayerPrefs.Save();
		NetworkUtils.localPlayerName = username;
		sfs = new SmartFox();
		NetworkUtils.connection = sfs;
		sfs.ThreadSafeMode = true;
		sfs.AddEventListener(SFSEvent.CONNECTION, OnConnection);
		sfs.AddEventListener(SFSEvent.LOGIN, OnLogin);
		sfs.AddEventListener(SFSEvent.LOGIN_ERROR, OnLoginError);
		sfs.AddEventListener(SFSEvent.ROOM_JOIN, OnJoinRoom);
		sfs.AddEventListener(SFSEvent.ROOM_JOIN_ERROR, OnJoinRoomError);
		sfs.AddEventListener(SFSEvent.UDP_INIT, OnUDPInit);
		sfs.AddEventListener(SFSEvent.EXTENSION_RESPONSE, OnExtensionResponce);
	}

	public void Connect()
	{
		abort = false;
		DisplayConnectingPopUp();
		Init();
		if (isLocal)
		{
			sfs.Connect(ServerInfo.SERVER_LOCAL.Host_TCP, ServerInfo.SERVER_LOCAL.Port_TCP);
		}
		else if (isTestServer)
		{
			sfs.Connect(ServerInfo.SERVER_TEST.Host_TCP, ServerInfo.SERVER_TEST.Port_TCP);
		}
		else if (region == ServerRegion.EU)
		{
			sfs.Connect(ServerInfo.SERVER_EU.Host_TCP, ServerInfo.SERVER_EU.Port_TCP);
		}
		else if (region == ServerRegion.USA)
		{
			sfs.Connect(ServerInfo.SERVER_USA.Host_TCP, ServerInfo.SERVER_USA.Port_TCP);
		}
	}

	public void Abort()
	{
		abort = true;
		Disconnect();
	}

	private void Disconnect()
	{
		if (sfs != null)
		{
			sfs.Disconnect();
		}
		udpInit = false;
		waitingForUDP = false;
	}

	private void OnExtensionResponce(BaseEvent e)
	{
		string text = (string)e.Params["cmd"];
		SFSObject sFSObject = (SFSObject)e.Params["params"];
		if (text == "SERVER.ALLOW.CONNECTION")
		{
			switch (sFSObject.GetInt("ERROR.CODE"))
			{
			case -1:
				OnValidated();
				break;
			case 0:
				DisplayServerDownPopUp();
				NetworkUtils.Disconnect();
				break;
			case 1:
				DisplayUpdateRequiredPopUp();
				NetworkUtils.Disconnect();
				break;
			}
		}
	}

	private void OnConnection(BaseEvent e)
	{
		if (abort)
		{
			Disconnect();
			return;
		}
		if ((bool)e.Params["success"])
		{
			sfs.Send(new LoginRequest(string.Empty, string.Empty, zoneName));
			return;
		}
		DisplayUnknownErrorPopUp(1);
		NetworkUtils.Disconnect();
		DebugCanvas.Log("OnConnection FAIL");
	}

	private void OnLogin(BaseEvent e)
	{
		if (abort)
		{
			Disconnect();
			return;
		}
		string val = "google";
		if (packagesManager.whichStore == App_Stores.Amazon)
		{
			val = "amazon";
		}
		else if (packagesManager.whichStore == App_Stores.Google)
		{
			val = "google";
		}
		else if (packagesManager.whichStore == App_Stores.IOS)
		{
			val = "apple";
		}
		baseEvent = e;
		ISFSObject iSFSObject = new SFSObject();
		iSFSObject.PutUtfString("STORE", val);
		iSFSObject.PutUtfString("VERSION", version);
		NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.VALIDATE", iSFSObject));
	}

	private void OnValidated()
	{
		if (abort)
		{
			Disconnect();
			return;
		}
		if (isLocal)
		{
			sfs.InitUDP(ServerInfo.SERVER_LOCAL.Host_UDP, ServerInfo.SERVER_LOCAL.Port_UDP);
		}
		else if (isTestServer)
		{
			sfs.InitUDP(ServerInfo.SERVER_TEST.Host_UDP, ServerInfo.SERVER_TEST.Port_UDP);
		}
		else if (region == ServerRegion.EU)
		{
			sfs.InitUDP(ServerInfo.SERVER_EU.Host_UDP, ServerInfo.SERVER_EU.Port_UDP);
		}
		else if (region == ServerRegion.USA)
		{
			sfs.InitUDP(ServerInfo.SERVER_USA.Host_UDP, ServerInfo.SERVER_USA.Port_UDP);
		}
		NetworkUtils.localPlayerID = ((User)baseEvent.Params["user"]).Id;
		if (!isTestRoom)
		{
			List<Room> roomListFromGroup = sfs.GetRoomListFromGroup("default");
			for (int i = 0; i < roomListFromGroup.Count; i++)
			{
				if (roomListFromGroup[i].UserCount < roomListFromGroup[i].MaxUsers && roomListFromGroup[i].Name != "TestRoom")
				{
					sfs.Send(new JoinRoomRequest(roomListFromGroup[i].Name));
					return;
				}
			}
			NetworkUtils.Disconnect();
			DisplayUnknownErrorPopUp(2);
		}
		else
		{
			sfs.Send(new JoinRoomRequest("TestRoom"));
		}
	}

	private void OnLoginError(BaseEvent e)
	{
		DebugCanvas.Log("LOGGED IN FAILED " + e.Params["errorMessage"]);
		NetworkUtils.Disconnect();
		DisplayUnknownErrorPopUp(3);
	}

	private void OnJoinRoom(BaseEvent e)
	{
		if (abort)
		{
			Disconnect();
			return;
		}
		baseEvent = e;
		if (udpInit)
		{
			FinalizeConnection();
		}
		else
		{
			waitingForUDP = true;
		}
	}

	private void FinalizeConnection()
	{
		NetworkUtils.connectedRoom = (Room)baseEvent.Params["room"];
		sfs.RemoveAllEventListeners();
		SceneManager.LoadScene("MultiplayerScene");
	}

	private void OnJoinRoomError(BaseEvent e)
	{
		DebugCanvas.Log("JOIN ROOM ERROR: " + e.Params["errorMessage"]);
		NetworkUtils.Disconnect();
		DisplayUnknownErrorPopUp(4);
	}

	private void OnUDPInit(BaseEvent evt)
	{
		if (abort)
		{
			Disconnect();
		}
		else if ((bool)evt.Params["success"])
		{
			udpInit = true;
			if (waitingForUDP)
			{
				FinalizeConnection();
			}
			DebugCanvas.Log("UDP init succeed!");
		}
		else
		{
			udpInit = false;
			DebugCanvas.Log("UDP init failed!");
			NetworkUtils.Disconnect();
			DisplayUnknownErrorPopUp(5);
		}
	}

	private void DisplayConnectingPopUp()
	{
		gameUi_Manager.OpenConnectScreen();
	}

	private void DisplayUpdateRequiredPopUp()
	{
		gameUi_Manager.UpdateRequiredPopUp();
		gameUi_Manager.CloseConnectScreen();
	}

	private void DisplayServerDownPopUp()
	{
		gameUi_Manager.ServerDownPopUp();
		gameUi_Manager.CloseConnectScreen();
	}

	private void DisplayUnknownErrorPopUp(int id)
	{
		gameUi_Manager.UnknownErrorPopUp();
		gameUi_Manager.CloseConnectScreen();
	}
}
