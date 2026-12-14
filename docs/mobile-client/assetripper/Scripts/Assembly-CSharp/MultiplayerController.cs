using Sfs2X.Entities.Data;
using Sfs2X.Requests;
using UnityEngine;

public class MultiplayerController : MonoBehaviour
{
	[Header("REFERENCES")]
	public Shapes_Manager shapesManager;

	public Audio_Manager audioManager;

	public GameUi_Manager gameUi_Manager;

	public Diamonds_Manager diamondsManager;

	public GameController gc;

	public MultiplayerBulletPoolManager multiplayerBulletPoolManager;

	public Particles_Manager particles_Manager;

	[Header("PREFABS")]
	public GameObject enemy;

	private float expMultiplayer = 0.25f;

	public int counterD;

	public int counterS;

	private float lastTime_SendPlayerUpdatePosition = -100f;

	private float timeBetween_SendPlayerUpdatePosition = 0.1f;

	private float lastTime_SendPlayerUpdateInfo = -100f;

	private float timeBetween_SendPlayerUpdateInfo = 0.1f;

	private float lastTime_SendMobTargetUpdate = -100f;

	private float timeBetween_SendMobTargetUpdate = 0.06f;

	public void Receive_AddEnemie(int ID, string name, Vector3 position, Vector3 rotation, float healthPercent, int exp, bool isProtected, string upgradeName, int buffID, string bodyName, int stars)
	{
		if (!NetworkUtils.PlayersInRoom.ContainsKey(ID))
		{
			AllReferencesManager component = Object.Instantiate(enemy, position, Quaternion.identity).GetComponent<AllReferencesManager>();
			component.upgradeManager.Reset();
			component.rotateTr.rotation = Quaternion.Euler(rotation);
			component.multiplayerEnemyMovement.NextUpdate(position, rotation, healthPercent, exp, isProtected);
			if (upgradeName != string.Empty)
			{
				component.upgradeManager.SetBaseUpgrade(gc.GetUpgradeByName(upgradeName));
			}
			if (buffID != -1)
			{
				component.upgradeManager.SetBuff(gc.GetBuffByID(buffID));
			}
			component.multiplayerEnemyMovement.SetSelectedBody(bodyName);
			component.gameObject.name = ID + string.Empty;
			component.multiplayerEnemyMovement.SetName(name);
			component.multiplayerEnemyMovement.SetStars(stars);
			NetworkUtils.PlayersInRoom.Add(ID, new PlayerInfo(ID, name, component));
			if (healthPercent == 0f)
			{
				Receive_EnemyDied(ID);
			}
		}
		else
		{
			DebugCanvas.Log("Receive_AddEnemie: ID already exists! " + ID);
		}
	}

	public void Receive_UpdateEnemiePosition(int ID, Vector3 position, Vector3 rotation)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(ID))
		{
			NetworkUtils.PlayersInRoom[ID].referencesManager.multiplayerEnemyMovement.NextUpdate_Position(position, rotation);
		}
		else
		{
			DebugCanvas.Log("Receive_UpdateEnemiePosition: ID does not exist! " + ID);
		}
	}

	public void Receive_UpdateEnemieInfo(int ID, float healthPercent, int exp, bool isProtected)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(ID))
		{
			NetworkUtils.PlayersInRoom[ID].referencesManager.multiplayerEnemyMovement.NextUpdate_Info(healthPercent, exp, isProtected);
		}
		else
		{
			DebugCanvas.Log("Receive_UpdateEnemieInfo: ID does not exist!" + ID);
		}
	}

	public void Receive_RemoveEnemie(int ID)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(ID))
		{
			multiplayerBulletPoolManager.ResetWithID(ID);
			AllReferencesManager referencesManager = NetworkUtils.PlayersInRoom[ID].referencesManager;
			if (referencesManager.visibilityManager.isVisible)
			{
				audioManager.Lose();
			}
			referencesManager.protection_Manager.DestroyProtectionText();
			particles_Manager.PlayLoseParticle(referencesManager.thisTr.position);
			Object.Destroy(referencesManager.gameObject);
			NetworkUtils.PlayersInRoom.Remove(ID);
		}
		else
		{
			DebugCanvas.Log("Receive_RemoveEnemie: ID does not exist! " + ID);
		}
	}

	public void Receive_EnemyDied(int deadID)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(deadID))
		{
			AllReferencesManager referencesManager = NetworkUtils.PlayersInRoom[deadID].referencesManager;
			referencesManager.multiplayerEnemyMovement.Die();
		}
		else
		{
			DebugCanvas.Log("Receive_EnemyDied: ID does not exist! " + deadID);
		}
	}

	public void Receive_EnemyRespawn(int enemyID, Vector3 position, Vector3 rotation, int exp, string upgradeName, int buffID)
	{
		if (enemyID == NetworkUtils.localPlayerID)
		{
			return;
		}
		if (NetworkUtils.PlayersInRoom.ContainsKey(enemyID))
		{
			AllReferencesManager referencesManager = NetworkUtils.PlayersInRoom[enemyID].referencesManager;
			referencesManager.gameObject.SetActive(value: true);
			referencesManager.upgradeManager.Reset();
			referencesManager.thisTr.position = position;
			referencesManager.rotateTr.rotation = Quaternion.Euler(rotation);
			if (upgradeName != string.Empty)
			{
				referencesManager.upgradeManager.SetBaseUpgrade(gc.GetUpgradeByName(upgradeName));
			}
			if (buffID != -1)
			{
				referencesManager.upgradeManager.SetBuff(gc.GetBuffByID(buffID));
			}
		}
		else
		{
			DebugCanvas.Log("Receive_EnemyRespawn: ID does not exist! " + enemyID);
		}
	}

	public void Receive_SpawnBullet(int ownerID, int bulletID, Vector3 position, Quaternion rotation, float speed, Vector3 scale)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(ownerID))
		{
			if (NetworkUtils.PlayersInRoom[ownerID].referencesManager.gameObject.activeInHierarchy)
			{
				NetworkUtils.PlayersInRoom[ownerID].referencesManager.shootManager.CanonsAnim();
			}
		}
		else
		{
			DebugCanvas.Log("Receive_SpawnBullet: ID does not exist! " + ownerID);
		}
		BulletInfo bulletInfo = multiplayerBulletPoolManager.Trigger(position, rotation, scale, bulletID);
		bulletInfo.bulletMovement_Multiplayer.Begin(speed);
	}

	public void Receive_DisableBullet(int bulletID)
	{
		gc.DisableBullet(bulletID + string.Empty);
	}

	public void Receive_EnemySpawnMob(int enemyID, int mobID, int mobType, Vector3 startPositionRange)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(enemyID))
		{
			NetworkUtils.PlayersInRoom[enemyID].referencesManager.mobGeneratingManager_Multiplayer.SpawnMob(mobID, mobType, startPositionRange);
		}
		else
		{
			DebugCanvas.Log("Receive_EnemySpawnMob: ID does not exist! " + enemyID);
		}
	}

	public void Receive_EnemyUpdateMobTarget(int enemyID, Vector3 localPosition, float speed)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(enemyID))
		{
			NetworkUtils.PlayersInRoom[enemyID].referencesManager.mobGeneratingManager_Multiplayer.UpdateTarget(localPosition, speed);
		}
		else
		{
			DebugCanvas.Log("Receive_EnemyUpdateMobTarget: ID does not exist! " + enemyID);
		}
	}

	public void Receive_EnemyStopShootingMobs(int enemyID)
	{
		if (NetworkUtils.PlayersInRoom.ContainsKey(enemyID))
		{
			NetworkUtils.PlayersInRoom[enemyID].referencesManager.mobGeneratingManager_Multiplayer.StopShooting();
		}
		else
		{
			DebugCanvas.Log("Receive_EnemyStopShootingMobs: ID does not exist! " + enemyID);
		}
	}

	public void Receive_ReceiveDamage(int senderID, int receiverID, float damage, Vector3 pushDir)
	{
		if (NetworkUtils.localPlayerID == receiverID)
		{
			int num = (int)(gc.playerReferencesManager.statsManager.TakeDamage(damage, pushDir, 3f) * expMultiplayer);
			if (num > 0)
			{
				Send_Died(senderID, num);
				gc.playerReferencesManager.playerMovement.Die();
			}
		}
		else if (NetworkUtils.PlayersInRoom.ContainsKey(receiverID))
		{
			NetworkUtils.PlayersInRoom[receiverID].referencesManager.multiplayerEnemyMovement.DamageTween();
		}
		else
		{
			DebugCanvas.Log("Receive_ReceiveDamage: ID does not exist! " + receiverID);
		}
	}

	public void Receive_EnemyUpgrade(int enemyID, string upgradeName)
	{
		if (!(upgradeName == string.Empty))
		{
			if (NetworkUtils.PlayersInRoom.ContainsKey(enemyID))
			{
				NetworkUtils.PlayersInRoom[enemyID].referencesManager.upgradeManager.SetBaseUpgrade(gc.GetUpgradeByName(upgradeName));
			}
			else
			{
				DebugCanvas.Log("Receive_EnemyUpgrade: ID does not exist! " + enemyID);
			}
		}
	}

	public void Receive_EnemyBuff(int enemyID, int buffID)
	{
		if (buffID != -1)
		{
			if (NetworkUtils.PlayersInRoom.ContainsKey(enemyID))
			{
				NetworkUtils.PlayersInRoom[enemyID].referencesManager.upgradeManager.SetBuff(gc.GetBuffByID(buffID));
			}
			else
			{
				DebugCanvas.Log("Receive_EnemyBuff: ID does not exist! " + enemyID);
			}
		}
	}

	public void Receive_Exp(int exp)
	{
		gc.playerReferencesManager.upgradeManager.EarnExp(exp);
	}

	public void Receive_SpawnDiamond(int diamondID, float xPos, float zPos)
	{
		counterD++;
		Positions positions = new Positions();
		positions.xPos = xPos;
		positions.zPos = zPos;
		ServerDiamond serverDiamond = new ServerDiamond();
		serverDiamond.ID = diamondID;
		serverDiamond.positionValues = positions;
		diamondsManager.MPInitDiamonds(serverDiamond);
	}

	public void Receive_ChangeDiamond(int diamondID, float xPos, float zPos)
	{
		if (diamondsManager.MPDiamondsLogic.ContainsKey(diamondID + string.Empty))
		{
			Positions positions = new Positions();
			positions.xPos = xPos;
			positions.zPos = zPos;
			ServerDiamond serverDiamond = new ServerDiamond();
			serverDiamond.ID = diamondID;
			serverDiamond.positionValues = positions;
			diamondsManager.MPDiamondsLogic[diamondID + string.Empty].serverDiamond = serverDiamond;
			diamondsManager.MPDiamondsLogic[diamondID + string.Empty].SetPosition();
		}
		else
		{
			DebugCanvas.Log("Receive_ChangeDiamond: ID does not exist! " + diamondID);
		}
	}

	public void Receive_Diamond()
	{
		gameUi_Manager.Consumables++;
	}

	public void Receive_SpawnShape(int shapeID, int shapeType, float xPos, float zPos)
	{
		counterS++;
		Positions positions = new Positions();
		positions.xPos = xPos;
		positions.zPos = zPos;
		ServerShape serverShape = new ServerShape();
		serverShape.ID = shapeID;
		serverShape.positionValues = positions;
		switch (shapeType)
		{
		case 0:
			serverShape.shapeType = Shapes.Cube;
			break;
		case 1:
			serverShape.shapeType = Shapes.Pyramid;
			break;
		case 2:
			serverShape.shapeType = Shapes.IcoSphere;
			break;
		}
		shapesManager.MPInitSpawnShapes(serverShape);
	}

	public void Receive_ChangeShape(int shapeID, float xPos, float zPos)
	{
		if (shapesManager.MPShapesTakeDamage.ContainsKey(shapeID + string.Empty))
		{
			Positions positions = new Positions();
			positions.xPos = xPos;
			positions.zPos = zPos;
			ServerShape serverShape = new ServerShape();
			serverShape.ID = shapeID;
			serverShape.positionValues = positions;
			shapesManager.MPShapesTakeDamage[shapeID + string.Empty].serverShape = serverShape;
			shapesManager.MPShapesTakeDamage[shapeID + string.Empty].SetPosition();
		}
		else
		{
			DebugCanvas.Log("Receive_ChangeShape: ID does not exist! " + shapeID);
		}
	}

	public void Receive_ChangeShapeHealth(int shapeID, float healthPercent)
	{
		if (shapesManager.MPShapesTakeDamage.ContainsKey(shapeID + string.Empty))
		{
			shapesManager.MPShapesTakeDamage[shapeID + string.Empty].SetPercentHealth(healthPercent);
			shapesManager.MPShapesTakeDamage[shapeID + string.Empty].TakeDamage();
		}
		else
		{
			DebugCanvas.Log("Receive_ChangeShapeHealth: ID does not exist! " + shapeID);
		}
	}

	public void Send_UserJoined(string name, Vector3 position, float yRot, int exp, string upgradeName, int buffID, string bodyName, int stars)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutUtfString("NAME", name);
			iSFSObject.PutFloat("POSX", position.x);
			iSFSObject.PutFloat("POSZ", position.z);
			iSFSObject.PutFloat("ROTY", yRot);
			iSFSObject.PutInt("EXP", exp);
			iSFSObject.PutUtfString("UPGRADE.NAME", upgradeName);
			iSFSObject.PutInt("BUFF.ID", buffID);
			iSFSObject.PutUtfString("BODY.NAME", bodyName);
			iSFSObject.PutInt("STARS", stars);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.JOINED", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_UpdatePlayerPosition(Vector3 position, float yRot)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutFloat("POSX", position.x);
			iSFSObject.PutFloat("POSZ", position.z);
			iSFSObject.PutFloat("ROTY", yRot);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.UPDATE_PLAYER_POSITION", iSFSObject, NetworkUtils.connectedRoom, useUDP: true));
		}
	}

	public void Send_UpdatePlayerInfo(float healthPercent, int exp, bool isProtected)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutFloat("HEALTH.PERCENT", healthPercent);
			iSFSObject.PutInt("EXP", exp);
			iSFSObject.PutBool("IS.PROTECTED", isProtected);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.UPDATE_PLAYER_INFO", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_Died(int killerID, int exp)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("ENEMY.ID", killerID);
			iSFSObject.PutInt("EXP", exp);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.DIED", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_SpawnBullet(int bulletID, Vector3 position, float yRot, float speed, float scale, float penetration)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("BULLET.ID", bulletID);
			iSFSObject.PutFloat("POSX", position.x);
			iSFSObject.PutFloat("POSZ", position.z);
			iSFSObject.PutFloat("ROTY", yRot);
			iSFSObject.PutFloat("SPEED", speed);
			iSFSObject.PutFloat("SCALE", scale);
			iSFSObject.PutFloat("PENETRATION", penetration);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.SPAWN_BULLET", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_DisableBullet(int bulletID)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("BULLET.ID", bulletID);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.DISABLE_BULLET", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_BulletHitBullet(int bulletA, int bulletB)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("BULLET.ID", bulletA);
			iSFSObject.PutInt("BULLET.B.ID", bulletB);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.BULLET_HIT_BULLET", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_Respawn(Vector3 position, float yRot, int exp, string upgradeName, int buffID)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutFloat("POSX", position.x);
			iSFSObject.PutFloat("POSZ", position.z);
			iSFSObject.PutFloat("ROTY", yRot);
			iSFSObject.PutInt("EXP", exp);
			iSFSObject.PutUtfString("UPGRADE.NAME", upgradeName);
			iSFSObject.PutInt("BUFF.ID", buffID);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.RESPAWN", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_SpawnMob(int mobID, int mobType, Vector3 position, float penetration)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("MOB.ID", mobID);
			iSFSObject.PutInt("MOB.TYPE", mobType);
			iSFSObject.PutFloat("POSX", position.x);
			iSFSObject.PutFloat("POSZ", position.z);
			iSFSObject.PutFloat("PENETRATION", penetration);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.SPAWN_MOB", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_UpdateMobTarget(Vector3 position, float speed)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutFloat("POSX", position.x);
			iSFSObject.PutFloat("POSZ", position.z);
			iSFSObject.PutFloat("SPEED", speed);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.UPDATE_MOB_TARGET", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_StopShootingMobs()
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject parameters = new SFSObject();
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.STOP_SHOOTING_MOBS", parameters, NetworkUtils.connectedRoom));
		}
	}

	public void Send_CrashEnemy(int enemyID, float damage, Vector3 dir)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("ENEMY.ID", enemyID);
			iSFSObject.PutFloat("DAMAGE", damage);
			iSFSObject.PutFloat("DIR.X", dir.x);
			iSFSObject.PutFloat("DIR.Z", dir.z);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.CRASH_ENEMY", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_Damage(int enemyID, float damage, int bulletID, Vector3 dir)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("ENEMY.ID", enemyID);
			iSFSObject.PutFloat("DAMAGE", damage);
			iSFSObject.PutInt("BULLET.ID", bulletID);
			iSFSObject.PutFloat("DIR.X", dir.x);
			iSFSObject.PutFloat("DIR.Z", dir.z);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.SHOOT_ENEMY", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_Upgrade(string upgradeName)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutUtfString("UPGRADE.NAME", upgradeName);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.UPGRADE", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_Buff(int buffID)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("BUFF.ID", buffID);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.BUFF", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_HitDiamond(int diamondID)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("DIAMOND.ID", diamondID);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.HIT_DIAMOND", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void Send_HitShape(int shapeID, float damage, int bulletID)
	{
		if (NetworkUtils.IsConnected())
		{
			ISFSObject iSFSObject = new SFSObject();
			iSFSObject.PutInt("SHAPE.ID", shapeID);
			iSFSObject.PutFloat("DAMAGE", damage);
			iSFSObject.PutInt("BULLET.ID", bulletID);
			NetworkUtils.connection.Send(new ExtensionRequest("CLIENT.HIT_SHAPE", iSFSObject, NetworkUtils.connectedRoom));
		}
	}

	public void SendPlayerUpdatePosition()
	{
		if (Time.time - lastTime_SendPlayerUpdatePosition >= timeBetween_SendPlayerUpdatePosition)
		{
			lastTime_SendPlayerUpdatePosition = Time.time;
			Send_UpdatePlayerPosition(gc.playerReferencesManager.thisTr.position, gc.playerReferencesManager.rotateTr.rotation.eulerAngles.y);
		}
	}

	public void SendPlayerUpdateInfo()
	{
		if (Time.time - lastTime_SendPlayerUpdateInfo >= timeBetween_SendPlayerUpdateInfo)
		{
			lastTime_SendPlayerUpdateInfo = Time.time;
			Send_UpdatePlayerInfo(gc.playerReferencesManager.statsManager.healthPercent, (int)gc.playerReferencesManager.upgradeManager.exp, gc.playerReferencesManager.statsManager.neverDie);
		}
	}

	public void SendMobTargetUpdate(Vector3 position, float speed)
	{
		if (Time.time - lastTime_SendMobTargetUpdate >= timeBetween_SendMobTargetUpdate)
		{
			lastTime_SendMobTargetUpdate = Time.time;
			Send_UpdateMobTarget(position, speed);
		}
	}
}
