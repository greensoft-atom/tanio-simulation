using UnityEngine;

public class BulletMovement_Singleplayer : MonoBehaviour
{
	public BulletMovement bulletMovement;

	private void OnEnable()
	{
		bulletMovement.Init(bulletMovement.localReferencesManager.statsManager.bulletSpeed);
	}

	private void Update()
	{
		bulletMovement.NextMove();
	}

	private void OnBecameInvisible()
	{
		if (!AllReferencesManager.isMulti)
		{
			bulletMovement.DisableBullet();
		}
	}
}
