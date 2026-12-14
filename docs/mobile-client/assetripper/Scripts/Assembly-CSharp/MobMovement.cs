using UnityEngine;

public class MobMovement : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	private Vector3 random;

	private Vector3 end;

	private Vector3 dir;

	private Transform thisTr;

	private float speed;

	private float smooth = 0.1f;

	public MobInfo mob { get; set; }

	private void Awake()
	{
		thisTr = GetComponent<Transform>();
		random = new Vector3(Random.Range(-0.8f, 0.8f), 0f, Random.Range(-0.9f, 0.9f));
	}

	private void LateUpdate()
	{
		speed = GetSpeed();
		end = GetTarget();
		dir = end - thisTr.localPosition;
		if (Vector3.Distance(thisTr.localPosition, end) >= speed * smooth * Time.deltaTime)
		{
			thisTr.localPosition = Vector3.Lerp(thisTr.localPosition, end, speed * smooth * Time.deltaTime);
		}
		if (!StopLookRotating())
		{
			if (dir != Vector3.zero)
			{
				thisTr.rotation = Quaternion.LookRotation(dir, Vector3.up);
			}
		}
		else
		{
			thisTr.rotation *= Quaternion.Euler(0f, 180f * Time.deltaTime, 0f);
		}
	}

	private float GetSpeed()
	{
		if (!localReferencesManager.isOnlinePlayer)
		{
			return localReferencesManager.mobGeneratingManager.speed;
		}
		return localReferencesManager.mobGeneratingManager_Multiplayer.speed;
	}

	private Vector3 GetTarget()
	{
		if (!localReferencesManager.isOnlinePlayer)
		{
			if (localReferencesManager.mobGeneratingManager.isShooting)
			{
				return localReferencesManager.mobGeneratingManager.target + random;
			}
		}
		else if (localReferencesManager.mobGeneratingManager_Multiplayer.isShooting)
		{
			return localReferencesManager.mobGeneratingManager_Multiplayer.target + random;
		}
		return GetRealStartPosition();
	}

	private bool StopLookRotating()
	{
		if (!localReferencesManager.isOnlinePlayer)
		{
			return localReferencesManager.mobGeneratingManager.stopLookRotating;
		}
		return localReferencesManager.mobGeneratingManager_Multiplayer.stopLookRotating;
	}

	public Vector3 GetRealStartPosition()
	{
		return mob.startPosRange * localReferencesManager.thisTr.lossyScale.x * 6f;
	}
}
