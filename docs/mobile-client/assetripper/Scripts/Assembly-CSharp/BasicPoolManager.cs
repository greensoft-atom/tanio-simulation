using System.Collections.Generic;
using UnityEngine;

public class BasicPoolManager : MonoBehaviour
{
	public GameObject item;

	public int startNumber;

	private List<GameObject> list;

	private void Awake()
	{
		list = new List<GameObject>();
		for (int i = 0; i < startNumber; i++)
		{
			AddToList();
		}
	}

	public GameObject Trigger(Vector3 position, Quaternion rotation, Vector3 scale)
	{
		foreach (GameObject item in list)
		{
			if (!item.activeInHierarchy)
			{
				Trigger(item, position, rotation, scale);
				return item;
			}
		}
		GameObject gameObject = AddToList();
		Trigger(gameObject, position, rotation, scale);
		return gameObject;
	}

	private void Trigger(GameObject go, Vector3 position, Quaternion rotation, Vector3 scale)
	{
		go.transform.localScale = scale / base.transform.localScale.x;
		go.transform.rotation = rotation;
		go.transform.position = position;
		go.gameObject.SetActive(value: true);
	}

	public void ResetEverything()
	{
		foreach (GameObject item in list)
		{
			item.SetActive(value: false);
		}
	}

	private GameObject AddToList()
	{
		GameObject gameObject = Object.Instantiate(item);
		gameObject.transform.SetParent(base.transform, worldPositionStays: true);
		list.Add(gameObject);
		return gameObject;
	}
}
