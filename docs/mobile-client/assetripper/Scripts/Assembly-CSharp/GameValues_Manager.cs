using System.Collections.Generic;
using UnityEngine;

public class GameValues_Manager : MonoBehaviour
{
	[Header("Values")]
	public Transform floor;

	public GameObject wall;

	public float floorSize;

	public float heightSpawn;

	public LayerMask spawnMask;

	private Vector3 Bounds;

	private Vector3 SpawnBounds;

	private Vector3 LevelSize;

	private float offset = 1f;

	public static List<string> Names = new List<string>
	{
		"Johny Hou", "Fonat", "Hi", "Come And Get Me", "Ha Ha Ha", "Jeny 2000", "Power Gun", "Soldier Pro", "Pro Guns", "Andy",
		"Tony Ty", "NoN33d", "Diamond Power", "How Oh", "Boom Boom", "Ja Ja Ja", "Hello!!!", "What", "Lucky Boy", "Bolt",
		"Counter", "Apiko", "Herta", "Lambodi", "MbaM", "Ch1cken", "Smart", "Sm4arto", "You Lose I Win", "Booom",
		"James", "Hooba", "PRO", "Team = Spin", "Dark Power", "asd", "Dafuq", "GOD", "team bro", "lalalal",
		"Little Bee", "Tank", "qwesdfui", "no ks!", "trump", "obama", "putin", "USA", "Jack", "Luci",
		"Go Go", "Montana2000", "Bemba", "Liong5k", "Jou", "Jo Jo", "Mouaaa", "123456", "Fish", "Blue",
		"chios", "go or dont go", "Boom Boom", "I am super", "Bat", "Greek Power", "Snow", "Black", "Sun", "Solar Sytem ",
		"2017", "Loading", "Fast Guns", "IP", "Geni 1986", "Java", "home alone", "Gr8", "Sniperrrr", "Super girl",
		"Im the top", "Dark power", "Extreme", "Biker", "gamer", "newbie", "dont kill me please", "overloard!!", "YOLO", "zero time",
		"plzzzzz", "BRAZIL", "br", "afk", "dont know"
	};

	public PlayerMovement playerMovement { get; set; }

	private void Awake()
	{
		SetLevelBounds();
	}

	public bool SetPlayer(GameObject player)
	{
		playerMovement = player.GetComponent<PlayerMovement>();
		bool flag = false;
		float x = Random.Range(0f - ReturnLevelBounds().x, ReturnLevelBounds().x);
		float z = Random.Range(0f - ReturnLevelBounds().z, ReturnLevelBounds().z);
		player.transform.position = new Vector3(x, heightSpawn, z);
		if (Physics.CheckBox(player.transform.position, Vector3.one * 5f, Quaternion.identity, spawnMask, QueryTriggerInteraction.Collide))
		{
			return false;
		}
		return true;
	}

	public Vector3 ReturnLevelBounds()
	{
		return SpawnBounds;
	}

	private void SetLevelBounds()
	{
		float num = 4f;
		floor.localScale = new Vector3(floorSize, floorSize, 1f);
		MeshRenderer component = floor.GetComponent<MeshRenderer>();
		Bounds = component.bounds.extents;
		SpawnBounds = Bounds - new Vector3(offset, 0f, offset);
		LevelSize = new Vector3(floorSize, 0f, floorSize);
		GameObject gameObject = Object.Instantiate(wall);
		gameObject.name = "Left Wall";
		gameObject.transform.SetParent(floor.transform.parent);
		gameObject.transform.localScale = new Vector3(2f, 1f, LevelSize.z + num);
		gameObject.transform.position = new Vector3(0f - Bounds.x - gameObject.transform.localScale.x / 2f, 0f, 0f);
		gameObject.transform.Find("Quad_Left").gameObject.SetActive(value: true);
		GameObject gameObject2 = Object.Instantiate(wall);
		gameObject2.name = "Right Wall";
		gameObject2.transform.SetParent(floor.transform.parent);
		gameObject2.transform.localScale = new Vector3(2f, 1f, LevelSize.z + num);
		gameObject2.transform.position = new Vector3(Bounds.x + gameObject2.transform.localScale.x / 2f, 0f, 0f);
		gameObject2.transform.Find("Quad_Right").gameObject.SetActive(value: true);
		GameObject gameObject3 = Object.Instantiate(wall);
		gameObject3.name = "Top Wall";
		gameObject3.transform.SetParent(floor.transform.parent);
		gameObject3.transform.localScale = new Vector3(LevelSize.x, 1f, 2f);
		gameObject3.transform.position = new Vector3(0f, 0f, Bounds.z + gameObject3.transform.localScale.z / 2f);
		gameObject3.transform.Find("Quad_Top").gameObject.SetActive(value: true);
		GameObject gameObject4 = Object.Instantiate(wall);
		gameObject4.name = "Bottom Wall";
		gameObject4.transform.SetParent(floor.transform.parent);
		gameObject4.transform.localScale = new Vector3(LevelSize.x, 1f, 2f);
		gameObject4.transform.position = new Vector3(0f, 0f, 0f - Bounds.z - gameObject4.transform.localScale.z / 2f);
		gameObject4.transform.Find("Quad_Bottom").gameObject.SetActive(value: true);
	}

	public string GetName(string previousName)
	{
		if (previousName != null)
		{
			Names.Add(previousName);
		}
		string text = Names[Random.Range(0, Names.Count)];
		Names.Remove(text);
		return text;
	}
}
