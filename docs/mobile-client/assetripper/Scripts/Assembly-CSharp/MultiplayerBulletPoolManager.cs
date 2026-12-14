using System.Collections.Generic;
using UnityEngine;

public class MultiplayerBulletPoolManager : MonoBehaviour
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

	public BulletInfo Trigger(Vector3 position, Quaternion rotation, Vector3 scale, int ID)
	{
		BulletInfo bulletInfo = null;
		BulletInfo value;
		foreach (KeyValuePair<string, BulletInfo> item in gameController.bulletsInRoom)
		{
			value = item.Value;
			if (value.isMultiplayerBullet && value.ID == ID)
			{
				Trigger(value, position, rotation, scale);
				return value;
			}
			if (bulletInfo == null && value.isMultiplayerBullet && value.ID == -1)
			{
				bulletInfo = value;
			}
		}
		if (bulletInfo != null)
		{
			value = bulletInfo;
			SetupBullet(value, ID);
			Trigger(value, position, rotation, scale);
			return value;
		}
		value = AddToList();
		SetupBullet(value, ID);
		Trigger(value, position, rotation, scale);
		return value;
	}

	private void Trigger(BulletInfo cb, Vector3 position, Quaternion rotation, Vector3 scale)
	{
		cb.transform.position = position;
		cb.transform.rotation = rotation;
		cb.transform.localScale = new Vector3(scale.x, scale.x, scale.x);
		cb.shadow.position = new Vector3(position.x, 0f, position.z);
		cb.gameObject.SetActive(value: true);
	}

	private void SetupBullet(BulletInfo cb, int ID)
	{
		cb.ID = ID;
	}

	public void ResetEverything()
	{
		foreach (KeyValuePair<string, BulletInfo> item in gameController.bulletsInRoom)
		{
			item.Value.gameObject.SetActive(value: false);
		}
	}

	public void ResetWithID(int ID)
	{
		foreach (KeyValuePair<string, BulletInfo> item in gameController.bulletsInRoom)
		{
			int num = item.Value.ID / 1000;
			if (num == ID)
			{
				item.Value.ID = -1;
			}
		}
	}

	private BulletInfo AddToList()
	{
		int nextMultiplayerBulletID = gameController.GetNextMultiplayerBulletID();
		GameObject gameObject = Object.Instantiate(item);
		gameObject.name = nextMultiplayerBulletID + string.Empty;
		gameObject.transform.SetParent(base.transform, worldPositionStays: true);
		gameObject.SetActive(value: false);
		BulletInfo bulletInfo = new BulletInfo(gameObject, -1);
		bulletInfo.isMultiplayerBullet = true;
		AddToList(gameObject.name, bulletInfo);
		return bulletInfo;
	}

	public void AddToList(string key, BulletInfo bullet)
	{
		gameController.AddBullet(key, bullet);
	}
}
