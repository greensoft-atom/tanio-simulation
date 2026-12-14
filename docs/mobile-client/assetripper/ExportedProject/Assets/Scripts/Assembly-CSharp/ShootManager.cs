using System.Collections;
using DG.Tweening;
using UnityEngine;

public class ShootManager : MonoBehaviour
{
	[Header("VALUES")]
	public Ease ease;

	public AllReferencesManager localReferencesManager;

	private float lastShootTime = -100f;

	private float shootY = 2f;

	private int count;

	private CannonInfo currentCanon;

	private bool isShooting;

	private bool isUpdating;

	private float timeBetween = 0.1f;

	private float lastTime = -100f;

	private void Start()
	{
		shootY = localReferencesManager.gameController.shootY;
	}

	public bool Shoot()
	{
		if (isUpdating)
		{
			return false;
		}
		if (Time.time - lastShootTime >= localReferencesManager.statsManager.timeBetweenSots)
		{
			isShooting = true;
			lastShootTime = Time.time;
			count = 0;
			for (int i = 0; i < currentCanon.barrels.Length; i++)
			{
				Vector3 position = currentCanon.barrels[count].position;
				position.y = shootY;
				BulletInfo bulletInfo = localReferencesManager.bulletPoolManager.Trigger(position, currentCanon.barrels[count].rotation, currentCanon.barrels[count].lossyScale, localReferencesManager);
				if (AllReferencesManager.isMulti)
				{
					localReferencesManager.multiplayerController.Send_SpawnBullet(bulletInfo.ID, position, bulletInfo.transform.rotation.eulerAngles.y, localReferencesManager.statsManager.bulletSpeed, bulletInfo.transform.localScale.x, localReferencesManager.statsManager.penetration);
					if (!localReferencesManager.gameController.bulletsInRoom.ContainsKey(bulletInfo.ID + string.Empty))
					{
						localReferencesManager.gameController.AddBullet(bulletInfo.ID + string.Empty, bulletInfo);
					}
					else
					{
						localReferencesManager.gameController.bulletsInRoom[bulletInfo.ID + string.Empty] = bulletInfo;
					}
				}
				localReferencesManager.thisRb.AddForce(currentCanon.barrels[count].forward * -1f * (localReferencesManager.upgradeManager.currentBaseUpgrade.shootForce / (float)currentCanon.canons.Length), ForceMode.Impulse);
				count++;
			}
			if (localReferencesManager.visibilityManager.isVisible)
			{
				CanonsAnim();
			}
			isShooting = false;
			return true;
		}
		return false;
	}

	public void CanonsAnim()
	{
		if (Time.time - lastTime >= timeBetween)
		{
			lastTime = Time.time;
			for (int i = 0; i < currentCanon.barrels.Length; i++)
			{
				currentCanon.canons[i].localScale = currentCanon.canonScales[i];
				currentCanon.tweens[i].DORestart();
			}
		}
	}

	public void SetCanons(CannonInfo cc)
	{
		if (base.gameObject.activeInHierarchy)
		{
			StopCoroutine("SetCanons_CR");
			StartCoroutine("SetCanons_CR", cc);
		}
	}

	public IEnumerator SetCanons_CR(CannonInfo cc)
	{
		while (isShooting)
		{
			if (isUpdating)
			{
				isUpdating = false;
			}
			yield return null;
		}
		isUpdating = true;
		currentCanon = cc;
		isUpdating = false;
	}
}
