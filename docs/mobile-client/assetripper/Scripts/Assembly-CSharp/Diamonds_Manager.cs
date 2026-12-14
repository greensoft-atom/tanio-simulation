using System.Collections.Generic;
using UnityEngine;
using UnityEngine.SceneManagement;

public class Diamonds_Manager : MonoBehaviour
{
	public Dictionary<string, MPDiamondLogic> MPDiamondsLogic = new Dictionary<string, MPDiamondLogic>();

	private bool isMulti;

	private GameValues_Manager gameValues_Manager;

	[Header("Values")]
	public GameObject Diamond;

	public GameObject MPDiamond;

	public int startDiamond;

	private GameObject DiamondsParent;

	private void Awake()
	{
		DiamondsParent = new GameObject("Diamonds Parent");
		isMulti = SceneManager.GetActiveScene().name.Equals("MultiplayerScene");
		gameValues_Manager = GameObject.FindWithTag("GameValues_Manager").GetComponent<GameValues_Manager>();
		if (!isMulti)
		{
			InitDiamonds();
		}
	}

	private void InitDiamonds()
	{
		GameObject gameObject = new GameObject("Diamonds Parent");
		GameObject[] array = new GameObject[startDiamond];
		for (int i = 0; i < startDiamond; i++)
		{
			GameObject gameObject2 = Object.Instantiate(Diamond);
			gameObject2.name = "Diamond_" + i;
			gameObject2.transform.SetParent(gameObject.transform);
			gameObject2.SetActive(value: false);
			array[i] = gameObject2;
		}
		for (int j = 0; j < startDiamond; j++)
		{
			SetDiamond(array[j]);
		}
	}

	public void SetDiamond(GameObject diamond)
	{
		float x = Random.Range(0f - gameValues_Manager.ReturnLevelBounds().x, gameValues_Manager.ReturnLevelBounds().x);
		float y = diamond.transform.position.y;
		float z = Random.Range(0f - gameValues_Manager.ReturnLevelBounds().z, gameValues_Manager.ReturnLevelBounds().z);
		diamond.transform.position = new Vector3(x, y, z);
		if (Physics.CheckBox(diamond.transform.position, Vector3.one * 3f, Quaternion.identity, gameValues_Manager.spawnMask, QueryTriggerInteraction.Collide))
		{
			SetDiamond(diamond);
		}
		else
		{
			diamond.SetActive(value: true);
		}
	}

	public void MPInitDiamonds(ServerDiamond Diamonds)
	{
		GameObject gameObject = Object.Instantiate(MPDiamond);
		gameObject.name = Diamonds.ID + string.Empty;
		gameObject.transform.SetParent(DiamondsParent.transform);
		MPDiamondsLogic.Add(gameObject.name, gameObject.GetComponent<MPDiamondLogic>());
		MPDiamondsLogic[gameObject.name].serverDiamond = Diamonds;
		MPDiamondsLogic[gameObject.name].InitSetPosition();
	}
}
