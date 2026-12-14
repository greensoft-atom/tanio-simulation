using System.Collections.Generic;
using UnityEngine;

public class BulletPoolManager : MonoBehaviour
{
	public GameController gameController;

	public GameObject item;

	public int startNumber;

	private void Awake()
	{
		for (int i = 0; i < startNumber; i++)
		{
			AddToList();
		}
	}

	public BulletInfo Trigger(Vector3 position, Quaternion rotation, Vector3 scale, AllReferencesManager referencesManager)
	{
		foreach (KeyValuePair<string, BulletInfo> item in gameController.bulletsInRoom)
		{
			if (!item.Value.isMultiplayerBullet && !item.Value.gameObject.activeInHierarchy)
			{
				Trigger(item.Value, position, rotation, scale, referencesManager);
				return item.Value;
			}
		}
		BulletInfo bulletInfo = AddToList();
		Trigger(bulletInfo, position, rotation, scale, referencesManager);
		return bulletInfo;
	}

	private void Trigger(BulletInfo cb, Vector3 position, Quaternion rotation, Vector3 scale, AllReferencesManager referencesManager)
	{
		cb.bulletMovement.ID = cb.ID;
		cb.bulletMovement.localReferencesManager = referencesManager;
		cb.bulletLogic.localReferencesManager = referencesManager;
		cb.transform.position = position;
		cb.transform.rotation = rotation;
		cb.transform.localScale = new Vector3(scale.x, scale.x, scale.x);
		cb.shadow.position = new Vector3(position.x, 0f, position.z);
		cb.gameObject.SetActive(value: true);
	}

	public void ResetEverything()
	{
		foreach (KeyValuePair<string, BulletInfo> item in gameController.bulletsInRoom)
		{
			item.Value.gameObject.SetActive(value: false);
		}
	}

	private BulletInfo AddToList()
	{
		int nextBulletID = gameController.GetNextBulletID();
		GameObject gameObject = Object.Instantiate(item);
		gameObject.name = nextBulletID + string.Empty;
		gameObject.transform.SetParent(base.transform, worldPositionStays: true);
		gameObject.SetActive(value: false);
		BulletInfo bulletInfo = new BulletInfo(gameObject, nextBulletID);
		AddToList(gameObject.name, bulletInfo);
		return bulletInfo;
	}

	public void AddToList(string key, BulletInfo bullet)
	{
		gameController.AddBullet(key, bullet);
	}
}
