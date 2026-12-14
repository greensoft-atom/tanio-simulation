using Sfs2X;
using Sfs2X.Core;
using Sfs2X.Entities;
using Sfs2X.Entities.Data;
using TMPro;
using UnityEngine;
using UnityEngine.SceneManagement;

public class MessageHandler : MonoBehaviour
{
	public MPUi_Manager mpuimanager;

	public TextMeshProUGUI latencyText;

	public MultiplayerController mc;

	public GameController gc;

	private SmartFox sfs;

	[HideInInspector]
	public bool isGameOverUI;

	public void Begin()
	{
		if (NetworkUtils.connection.IsConnected)
		{
			sfs = NetworkUtils.connection;
			sfs.AddEventListener(SFSEvent.EXTENSION_RESPONSE, OnExtensionResponce);
			sfs.AddEventListener(SFSEvent.USER_EXIT_ROOM, OnUserLeft);
			sfs.AddEventListener(SFSEvent.CONNECTION_LOST, OnConnectionLost);
			sfs.AddEventListener(SFSEvent.PING_PONG, OnPingPong);
			sfs.EnableLagMonitor(enabled: true);
			Vector3 position = gc.playerReferencesManager.thisTr.position;
			float y = gc.playerReferencesManager.thisTr.rotation.eulerAngles.y;
			int exp = (int)gc.playerReferencesManager.upgradeManager.exp;
			string empty = string.Empty;
			int buffID = -1;
			string bodyName = PlayerPrefs_Players.LoadSelectedPlayer_Name();
			int stars = gc.playerReferencesManager.statsManager.stars;
			mc.Send_UserJoined(NetworkUtils.localPlayerName, position, y, exp, empty, buffID, bodyName, stars);
		}
		else
		{
			SceneManager.LoadScene("MainScene");
		}
	}

	private void Update()
	{
		if (sfs != null)
		{
			sfs.ProcessEvents();
		}
	}

	private void OnApplicationQuit()
	{
		mpuimanager.Menu();
	}

	private void OnApplicationPause(bool isPaused)
	{
		if (!isGameOverUI && isPaused)
		{
			mpuimanager.Menu();
		}
	}

	private void OnPingPong(BaseEvent evt)
	{
		latencyText.text = (int)evt.Params["lagValue"] + "ms";
	}

	private void OnConnectionLost(BaseEvent e)
	{
		NetworkUtils.Disconnect();
		SceneManager.LoadScene("MainScene");
	}

	private void OnExtensionResponce(BaseEvent e)
	{
		string e2 = (string)e.Params["cmd"];
		SFSObject objIn = (SFSObject)e.Params["params"];
		HandleMessage(e2, objIn);
	}

	private void OnUserLeft(BaseEvent e)
	{
		User user = (User)e.Params["user"];
		mc.Receive_RemoveEnemie(user.Id);
	}

	private void HandleMessage(string e, SFSObject objIn)
	{
		switch (e)
		{
		case "SERVER.USER.JOINED":
		{
			int num11 = objIn.GetInt("ENEMY.ID");
			if (num11 != NetworkUtils.localPlayerID)
			{
				string utfString3 = objIn.GetUtfString("NAME");
				Vector3 position4 = new Vector3(objIn.GetFloat("POSX"), 0f, objIn.GetFloat("POSZ"));
				Vector3 rotation2 = Vector3.up * objIn.GetFloat("ROTY");
				float healthPercent3 = objIn.GetFloat("HEALTH.PERCENT");
				int exp4 = objIn.GetInt("EXP");
				bool isProtected2 = objIn.GetBool("IS.PROTECTED");
				string utfString4 = objIn.GetUtfString("UPGRADE.NAME");
				int buffID3 = objIn.GetInt("BUFF.ID");
				string utfString5 = objIn.GetUtfString("BODY.NAME");
				int stars = objIn.GetInt("STARS");
				mc.Receive_AddEnemie(num11, utfString3, position4, rotation2, healthPercent3, exp4, isProtected2, utfString4, buffID3, utfString5, stars);
			}
			break;
		}
		case "SERVER.UPDATE.ENEMIE_POSITION":
		{
			int num7 = objIn.GetInt("ENEMY.ID");
			if (num7 != NetworkUtils.localPlayerID)
			{
				Vector3 position3 = new Vector3(objIn.GetFloat("POSX"), 2f, objIn.GetFloat("POSZ"));
				float y = objIn.GetFloat("ROTY");
				mc.Receive_UpdateEnemiePosition(num7, position3, new Vector3(0f, y, 0f));
			}
			break;
		}
		case "SERVER.UPDATE.ENEMIE_INFO":
		{
			int num9 = objIn.GetInt("ENEMY.ID");
			if (num9 != NetworkUtils.localPlayerID)
			{
				float healthPercent2 = objIn.GetFloat("HEALTH.PERCENT");
				int exp3 = objIn.GetInt("EXP");
				bool isProtected = objIn.GetBool("IS.PROTECTED");
				mc.Receive_UpdateEnemieInfo(num9, healthPercent2, exp3, isProtected);
			}
			break;
		}
		case "SERVER.SPAWN.BULLET":
		{
			int num3 = objIn.GetInt("OWNER.ID");
			if (num3 != NetworkUtils.localPlayerID)
			{
				int bulletID2 = objIn.GetInt("BULLET.ID");
				Vector3 position2 = new Vector3(objIn.GetFloat("POSX"), 2f, objIn.GetFloat("POSZ"));
				float num4 = objIn.GetFloat("ROTY");
				float speed2 = objIn.GetFloat("SPEED");
				float num5 = objIn.GetFloat("SCALE");
				mc.Receive_SpawnBullet(num3, bulletID2, position2, Quaternion.Euler(Vector3.up * num4), speed2, Vector3.one * num5);
			}
			break;
		}
		case "SERVER.RECEIVE.DAMAGE":
		{
			int senderID = objIn.GetInt("SENDER.ID");
			int receiverID = objIn.GetInt("RECEIVER.ID");
			float damage = objIn.GetFloat("DAMAGE");
			Vector3 pushDir = new Vector3(objIn.GetFloat("DIR.X"), 0f, objIn.GetFloat("DIR.Z"));
			mc.Receive_ReceiveDamage(senderID, receiverID, damage, pushDir);
			break;
		}
		case "SERVER.ENEMY.DIED":
		{
			int deadID = objIn.GetInt("ENEMY.ID");
			int num12 = objIn.GetInt("OWNER.ID");
			mc.Receive_EnemyDied(deadID);
			break;
		}
		case "SERVER.ENEMY.UPGRADE":
		{
			int num10 = objIn.GetInt("ENEMY.ID");
			if (num10 != NetworkUtils.localPlayerID)
			{
				string utfString2 = objIn.GetUtfString("UPGRADE.NAME");
				mc.Receive_EnemyUpgrade(num10, utfString2);
			}
			break;
		}
		case "SERVER.ENEMY.BUFF":
		{
			int num8 = objIn.GetInt("ENEMY.ID");
			if (num8 != NetworkUtils.localPlayerID)
			{
				int buffID2 = objIn.GetInt("BUFF.ID");
				mc.Receive_EnemyBuff(num8, buffID2);
			}
			break;
		}
		case "SERVER.ENEMY.SPAWN.MOB":
		{
			int num6 = objIn.GetInt("ENEMY.ID");
			if (num6 != NetworkUtils.localPlayerID)
			{
				int mobID = objIn.GetInt("MOB.ID");
				int mobType = objIn.GetInt("MOB.TYPE");
				Vector3 startPositionRange = new Vector3(objIn.GetFloat("POSX"), 0f, objIn.GetFloat("POSZ"));
				mc.Receive_EnemySpawnMob(num6, mobID, mobType, startPositionRange);
			}
			break;
		}
		case "SERVER.ENEMY.UPDATE.MOB.TARGET":
		{
			int num2 = objIn.GetInt("ENEMY.ID");
			if (num2 != NetworkUtils.localPlayerID)
			{
				Vector3 localPosition = new Vector3(objIn.GetFloat("POSX"), 0f, objIn.GetFloat("POSZ"));
				float speed = objIn.GetFloat("SPEED");
				mc.Receive_EnemyUpdateMobTarget(num2, localPosition, speed);
			}
			break;
		}
		case "SERVER.ENEMY.STOP.SHOOTING.MOBS":
		{
			int num = objIn.GetInt("ENEMY.ID");
			if (num != NetworkUtils.localPlayerID)
			{
				mc.Receive_EnemyStopShootingMobs(num);
			}
			break;
		}
		case "SERVER.DISABLE.BULLET":
		{
			int bulletID = objIn.GetInt("BULLET.ID");
			mc.Receive_DisableBullet(bulletID);
			break;
		}
		case "SERVER.USER.EARN.EXP":
		{
			int exp2 = objIn.GetInt("EXP");
			mc.Receive_Exp(exp2);
			break;
		}
		case "SERVER.SPAWN.DIAMONDS":
		{
			int diamondID2 = objIn.GetInt("DIAMOND.ID");
			float xPos4 = objIn.GetFloat("POSX");
			float zPos4 = objIn.GetFloat("POSZ");
			mc.Receive_SpawnDiamond(diamondID2, xPos4, zPos4);
			break;
		}
		case "SERVER.CHANGE.DIAMOND":
		{
			int diamondID = objIn.GetInt("DIAMOND.ID");
			float xPos3 = objIn.GetFloat("POSX");
			float zPos3 = objIn.GetFloat("POSZ");
			mc.Receive_ChangeDiamond(diamondID, xPos3, zPos3);
			break;
		}
		case "SERVER.USER.GOT.DIAMOND":
			mc.Receive_Diamond();
			break;
		case "SERVER.SPAWN.SHAPE":
		{
			int shapeID3 = objIn.GetInt("SHAPE.ID");
			int shapeType = objIn.GetInt("SHAPE.TYPE");
			float xPos2 = objIn.GetFloat("POSX");
			float zPos2 = objIn.GetFloat("POSZ");
			mc.Receive_SpawnShape(shapeID3, shapeType, xPos2, zPos2);
			break;
		}
		case "SERVER.CHANGE.SHAPE":
		{
			int shapeID2 = objIn.GetInt("SHAPE.ID");
			float xPos = objIn.GetFloat("POSX");
			float zPos = objIn.GetFloat("POSZ");
			mc.Receive_ChangeShape(shapeID2, xPos, zPos);
			break;
		}
		case "SERVER.CHANGE.SHAPE.HEALTH":
		{
			int shapeID = objIn.GetInt("SHAPE.ID");
			float healthPercent = objIn.GetFloat("HEALTH.PERCENT");
			mc.Receive_ChangeShapeHealth(shapeID, healthPercent);
			break;
		}
		case "SERVER.ENEMY.RESPAWN":
		{
			int enemyID = objIn.GetInt("ENEMY.ID");
			Vector3 position = new Vector3(objIn.GetFloat("POSX"), 0f, objIn.GetFloat("POSZ"));
			Vector3 rotation = Vector3.up * objIn.GetFloat("ROTY");
			int exp = objIn.GetInt("EXP");
			string utfString = objIn.GetUtfString("UPGRADE.NAME");
			int buffID = objIn.GetInt("BUFF.ID");
			mc.Receive_EnemyRespawn(enemyID, position, rotation, exp, utfString, buffID);
			break;
		}
		}
	}
}
