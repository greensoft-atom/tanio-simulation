using System.Collections.Generic;
using UnityEngine;

public class AIEnemies_Manager : MonoBehaviour
{
	public Dictionary<string, AIMovement> EnemiesAI = new Dictionary<string, AIMovement>();

	[Header("References")]
	public GameController gameController;

	public GameValues_Manager gameValues_Manager;

	public PlayerPrefs_Players playerPrefs_Players;

	[Header("Enemies")]
	public GameObject Enemy;

	public int enemyNumber;

	[Header("Values")]
	public float minSpawnEnemyDistance;

	[Range(0f, 1f)]
	public float possibilityBodies;

	public Color32[] EnemiesColor;

	private void Awake()
	{
		InstantiateEnemies();
		SpawnEnemies();
	}

	private void InstantiateEnemies()
	{
		GameObject gameObject = new GameObject("Enemies Parent");
		gameController.Enemies = new Transform[enemyNumber];
		for (int i = 0; i < enemyNumber; i++)
		{
			GameObject gameObject2 = Object.Instantiate(Enemy, new Vector3(0f, 100f, 0f), Quaternion.identity);
			gameObject2.name = "Enemy_" + i;
			gameObject2.transform.SetParent(gameObject.transform);
			gameObject2.SetActive(value: false);
			gameController.Enemies[i] = gameObject2.transform;
			EnemiesAI.Add(gameController.Enemies[i].name, gameController.Enemies[i].GetComponent<AIMovement>());
		}
	}

	private void SpawnEnemies()
	{
		for (int i = 0; i < enemyNumber; i++)
		{
			SetEnemy(gameController.Enemies[i].GetComponent<AIMovement>());
			string text = "Default";
			if (Random.value < possibilityBodies)
			{
				text = EnemyAvailableBodies();
			}
			if (text == "Default")
			{
				Color color = EnemiesColor[Random.Range(0, EnemiesColor.Length)];
				gameController.Enemies[i].Find("Mesh").Find("Bodies").Find(text)
					.GetComponent<MeshRenderer>()
					.material.color = color;
			}
			else
			{
				gameController.Enemies[i].Find("Mesh").Find("Bodies").Find("Default")
					.gameObject.SetActive(value: false);
				gameController.Enemies[i].Find("Mesh").Find("Bodies").Find(text)
					.gameObject.SetActive(value: true);
			}
			gameController.Enemies[i].GetComponent<AIMovement>().SetUpMeshValues(gameController.Enemies[i].Find("Mesh").Find("Bodies").Find(text));
			gameController.Enemies[i].GetComponent<AllReferencesManager>().SetRotationType(playerPrefs_Players.ReturnRotateType(text), gameController.Enemies[i].Find("Mesh").Find("Bodies").Find(text));
		}
	}

	public void SetEnemy(AIMovement enemyAI)
	{
		float x = Random.Range(0f - gameValues_Manager.ReturnLevelBounds().x, gameValues_Manager.ReturnLevelBounds().x);
		float z = Random.Range(0f - gameValues_Manager.ReturnLevelBounds().z, gameValues_Manager.ReturnLevelBounds().z);
		enemyAI.transform.position = new Vector3(x, gameValues_Manager.heightSpawn, z);
		float num = 100f;
		if (gameController.player != null)
		{
			num = Mathf.Abs(Vector3.Distance(enemyAI.transform.position, gameController.player.position));
		}
		if (Physics.CheckBox(enemyAI.transform.position, Vector3.one * 5f, Quaternion.identity, gameValues_Manager.spawnMask, QueryTriggerInteraction.Collide) || num < minSpawnEnemyDistance)
		{
			SetEnemy(enemyAI);
			return;
		}
		enemyAI.gameObject.SetActive(value: true);
		enemyAI.InitializeValues();
	}

	private string EnemyAvailableBodies()
	{
		string[] array = playerPrefs_Players.ReturnAllPlayers();
		return array[Random.Range(0, array.Length)];
	}
}
