using UnityEngine;

public class MobGeneratingManager_Multiplayer : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	public GameObject[] mobTriangles;

	public GameObject[] mobSquares;

	private MobInfo[] customMobTriangles;

	private MobInfo[] customMobSquares;

	private MobInfo[] currentMobs;

	private Vector3 end;

	[HideInInspector]
	public bool isShooting;

	[HideInInspector]
	public bool stopLookRotating = true;

	private int initializedTriangles;

	public Vector3 target { get; set; }

	public float speed { get; set; }

	private void Awake()
	{
		customMobTriangles = new MobInfo[mobTriangles.Length];
		customMobSquares = new MobInfo[mobSquares.Length];
		for (int i = 0; i < customMobTriangles.Length; i++)
		{
			mobTriangles[i].name = "MOB_NOT_INITIALIZED";
			customMobTriangles[i] = new MobInfo(mobTriangles[i], Vector3.zero, null, -1);
		}
		for (int j = 0; j < customMobSquares.Length; j++)
		{
			mobSquares[j].name = "MOB_NOT_INITIALIZED";
			customMobSquares[j] = new MobInfo(mobSquares[j], Vector3.zero, null, -1);
		}
	}

	public void Init(int mobType)
	{
		switch (mobType)
		{
		case 0:
			currentMobs = customMobTriangles;
			break;
		case 1:
			currentMobs = customMobSquares;
			break;
		}
	}

	public void SpawnMob(int ID, int mobType, Vector3 startPositionRange)
	{
		Init(mobType);
		MobInfo mobInfo = null;
		if (localReferencesManager.gameController.mobsInRoom.ContainsKey(ID + string.Empty))
		{
			mobInfo = localReferencesManager.gameController.mobsInRoom[ID + string.Empty];
		}
		else
		{
			switch (mobType)
			{
			case 0:
			{
				for (int j = 0; j < customMobTriangles.Length; j++)
				{
					if (customMobTriangles[j].ID == -1)
					{
						mobInfo = customMobTriangles[j];
						mobInfo.ID = ID;
						mobInfo.gameObject.name = ID + string.Empty;
						localReferencesManager.gameController.AddMob(mobInfo.ID + string.Empty, mobInfo);
						break;
					}
				}
				break;
			}
			case 1:
			{
				for (int i = 0; i < customMobSquares.Length; i++)
				{
					if (customMobSquares[i].ID == -1)
					{
						mobInfo = customMobSquares[i];
						mobInfo.ID = ID;
						mobInfo.gameObject.name = ID + string.Empty;
						localReferencesManager.gameController.AddMob(mobInfo.ID + string.Empty, mobInfo);
						break;
					}
				}
				break;
			}
			}
		}
		if (mobInfo == null)
		{
			DebugCanvas.Log("ERROR FINDING MOB!");
			return;
		}
		mobInfo.startPosRange = startPositionRange;
		mobInfo.transform.localPosition = mobInfo.mobMovement.GetRealStartPosition();
		mobInfo.gameObject.SetActive(value: true);
	}

	public void StartShooting()
	{
		isShooting = true;
		stopLookRotating = false;
	}

	public void StopShooting()
	{
		isShooting = false;
		stopLookRotating = true;
	}

	public void UpdateTarget(Vector3 localPosition, float speed)
	{
		this.speed = speed;
		target = localPosition;
		if (!isShooting)
		{
			StartShooting();
		}
	}
}
