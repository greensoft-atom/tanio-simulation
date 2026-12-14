using System;
using System.Collections;
using UnityEngine;

public class MobGeneratingManager : MonoBehaviour
{
	[Header("REFERENCES")]
	public AllReferencesManager localReferencesManager;

	public GameObject[] mobTriangles;

	public GameObject[] mobSquares;

	private MobInfo[] customMobTriangles;

	private MobInfo[] customMobSquares;

	private MobInfo[] currentMobs;

	[HideInInspector]
	public bool isShooting;

	[HideInInspector]
	public bool stopLookRotating = true;

	private bool canPlay;

	private bool sentStopShootingToServer;

	private Vector3 end;

	private Vector3[] positionsTriangles;

	private Vector3[] positionsSquares;

	public Vector3 target { get; set; }

	public float speed { get; set; }

	private void Awake()
	{
		customMobTriangles = new MobInfo[mobTriangles.Length];
		customMobSquares = new MobInfo[mobSquares.Length];
		for (int i = 0; i < customMobTriangles.Length; i++)
		{
			int nextBulletID = localReferencesManager.gameController.GetNextBulletID();
			mobTriangles[i].name = nextBulletID + string.Empty;
			customMobTriangles[i] = new MobInfo(mobTriangles[i], Vector3.zero, localReferencesManager, nextBulletID);
			localReferencesManager.gameController.AddMob(mobTriangles[i].name, customMobTriangles[i]);
		}
		for (int j = 0; j < customMobSquares.Length; j++)
		{
			int nextBulletID = localReferencesManager.gameController.GetNextBulletID();
			mobSquares[j].name = nextBulletID + string.Empty;
			customMobSquares[j] = new MobInfo(mobSquares[j], Vector3.zero, localReferencesManager, nextBulletID);
			localReferencesManager.gameController.AddMob(mobSquares[j].name, customMobSquares[j]);
		}
		InitSphericalPositions();
	}

	private void LateUpdate()
	{
		if (!canPlay || currentMobs.Length == 0)
		{
			return;
		}
		speed = localReferencesManager.statsManager.bulletSpeed;
		for (int i = 0; i < currentMobs.Length; i++)
		{
			if (!currentMobs[i].gameObject.activeInHierarchy && !currentMobs[i].isGenerating)
			{
				currentMobs[i].isGenerating = true;
				StartCoroutine("RegenerateMob", currentMobs[i]);
			}
		}
		if (isShooting)
		{
			end = localReferencesManager.rotateTr.forward * 15f;
			stopLookRotating = false;
			if (AllReferencesManager.isMulti)
			{
				sentStopShootingToServer = false;
				localReferencesManager.multiplayerController.SendMobTargetUpdate(end, localReferencesManager.statsManager.bulletSpeed);
			}
		}
		else
		{
			end = Vector3.zero;
			stopLookRotating = true;
			if (AllReferencesManager.isMulti && !sentStopShootingToServer)
			{
				sentStopShootingToServer = true;
				localReferencesManager.multiplayerController.Send_StopShootingMobs();
			}
		}
		target = end;
	}

	private void InitSphericalPositions()
	{
		positionsTriangles = new Vector3[customMobTriangles.Length];
		float num = 360f / (float)customMobTriangles.Length;
		float num2 = 0f;
		for (int i = 0; i < customMobTriangles.Length; i++)
		{
			float f = num2 * ((float)Math.PI / 180f);
			float x = Mathf.Cos(f);
			float z = Mathf.Sin(f);
			ref Vector3 reference = ref positionsTriangles[i];
			reference = new Vector3(x, 0f, z);
			num2 += num;
		}
		positionsSquares = new Vector3[customMobSquares.Length];
		num = 360f / (float)customMobSquares.Length;
		for (int j = 0; j < customMobSquares.Length; j++)
		{
			float f = num2 * ((float)Math.PI / 180f);
			float x = Mathf.Cos(f);
			float z = Mathf.Sin(f);
			ref Vector3 reference2 = ref positionsSquares[j];
			reference2 = new Vector3(x, 0f, z);
			num2 += num;
		}
	}

	private Vector3 GetRandomPosition()
	{
		float num = UnityEngine.Random.Range(0f, 1f);
		float num2 = 1f - num;
		if (UnityEngine.Random.Range(0, 2) == 0)
		{
			num *= -1f;
		}
		if (UnityEngine.Random.Range(0, 2) == 0)
		{
			num2 *= -1f;
		}
		return new Vector3(num2, 0f, num) * UnityEngine.Random.Range(3f, 6f) * localReferencesManager.thisTr.lossyScale.x * 2f;
	}

	private Vector3 GetSphericalPosition(int i, MobType type)
	{
		return type switch
		{
			MobType.TRIANGLE => positionsTriangles[i], 
			MobType.SQUARE => positionsSquares[i], 
			_ => Vector3.zero, 
		};
	}

	private void SetupMob(MobInfo mob)
	{
		mob.isGenerating = false;
		mob.transform.localPosition = mob.mobMovement.GetRealStartPosition();
		mob.gameObject.SetActive(value: true);
		if (AllReferencesManager.isMulti)
		{
			int mobType = 0;
			switch (localReferencesManager.upgradeManager.currentBaseUpgrade.mobType)
			{
			case MobType.TRIANGLE:
				mobType = 0;
				break;
			case MobType.SQUARE:
				mobType = 1;
				break;
			}
			localReferencesManager.multiplayerController.Send_SpawnMob(mob.ID, mobType, mob.startPosRange, localReferencesManager.statsManager.penetration);
		}
	}

	private IEnumerator MobGeneration()
	{
		MobType type = localReferencesManager.upgradeManager.currentBaseUpgrade.mobType;
		int maxMobs = 0;
		switch (type)
		{
		case MobType.TRIANGLE:
			maxMobs = customMobTriangles.Length;
			break;
		case MobType.SQUARE:
			maxMobs = customMobSquares.Length;
			break;
		}
		for (int i = 0; i < maxMobs; i++)
		{
			yield return new WaitForSeconds(localReferencesManager.statsManager.timeBetweenSots);
			currentMobs[i].startPosRange = GetSphericalPosition(i, type);
			SetupMob(currentMobs[i]);
		}
	}

	private IEnumerator RegenerateMob(MobInfo mob)
	{
		yield return new WaitForSeconds(localReferencesManager.statsManager.timeBetweenSots);
		SetupMob(mob);
	}

	public void Begin()
	{
		if (localReferencesManager.upgradeManager.currentBaseUpgrade.mobType == MobType.TRIANGLE)
		{
			currentMobs = customMobTriangles;
		}
		else
		{
			currentMobs = customMobSquares;
		}
		canPlay = true;
		StartCoroutine("MobGeneration");
	}

	public void Stop()
	{
		canPlay = false;
		StopAllCoroutines();
		if (currentMobs != null && currentMobs.Length != 0)
		{
			for (int i = 0; i < currentMobs.Length; i++)
			{
				DisableMob(currentMobs[i].ID);
			}
		}
	}

	public void StartShooting()
	{
		isShooting = true;
	}

	public void StopShooting()
	{
		isShooting = false;
	}

	private void DisableMob(int ID)
	{
		if (AllReferencesManager.isMulti && localReferencesManager.isPlayer)
		{
			localReferencesManager.multiplayerController.Send_DisableBullet(ID);
		}
		localReferencesManager.gameController.mobsInRoom[ID + string.Empty].gameObject.SetActive(value: false);
	}
}
