using System.Collections.Generic;
using UnityEngine;
using UnityEngine.SceneManagement;

public class Shapes_Manager : MonoBehaviour
{
	public Dictionary<string, ShapeValues> ShapesValues = new Dictionary<string, ShapeValues>();

	public Dictionary<string, MPShapeTakeDamage> MPShapesTakeDamage = new Dictionary<string, MPShapeTakeDamage>();

	private bool isMulti;

	private GameValues_Manager gameValues_Manager;

	[Header("Values")]
	public GameObject Cube;

	public GameObject Pyramid;

	public GameObject IcoSphere;

	public GameObject MPCube;

	public GameObject MPPyramid;

	public GameObject MPIcoSphere;

	public int startShapes;

	private GameObject[] Cubes;

	private GameObject[] Pyramids;

	private GameObject[] IcoSpheres;

	private float possibilityCube = 0.6f;

	private float possibilityPyramid = 0.25f;

	private float possibilityIcoSphere = 0.15f;

	private GameObject CubesParent;

	private GameObject PyramidsParent;

	private GameObject IcoSpheresParent;

	private void Awake()
	{
		CubesParent = new GameObject("Cubes Parent");
		PyramidsParent = new GameObject("Pyramids Parent");
		IcoSpheresParent = new GameObject("IcoSpheres Parent");
		isMulti = SceneManager.GetActiveScene().name.Equals("MultiplayerScene");
		gameValues_Manager = GameObject.FindWithTag("GameValues_Manager").GetComponent<GameValues_Manager>();
		if (!isMulti)
		{
			InitSpawnShapes();
		}
	}

	private void InitSpawnShapes()
	{
		float num = possibilityCube;
		float num2 = possibilityCube + possibilityPyramid;
		float num3 = possibilityCube + possibilityPyramid + possibilityIcoSphere;
		if (num3 != 1f)
		{
			Debug.LogError("Possibilities sum is wrong! Set Possibitilies again!");
			Debug.Break();
		}
		GameObject gameObject = new GameObject("Cubes Parent");
		GameObject gameObject2 = new GameObject("Pyramids Parent");
		GameObject gameObject3 = new GameObject("IcoSpheres Parent");
		GameObject[] array = new GameObject[startShapes];
		int num4 = 0;
		int num5 = 0;
		int num6 = 0;
		for (int i = 0; i < startShapes; i++)
		{
			float value = Random.value;
			if (value < num)
			{
				GameObject gameObject4 = Object.Instantiate(Cube, new Vector3(0f, 100f, 0f), Quaternion.identity);
				gameObject4.name = "Cube_" + num4;
				gameObject4.transform.SetParent(gameObject.transform);
				gameObject4.SetActive(value: false);
				ShapeValues shapeValues = new ShapeValues();
				shapeValues.shapeLogic = gameObject4.GetComponent<ShapeLogic>();
				shapeValues.shapeTakeDamage = gameObject4.GetComponent<ShapeTakeDamage>();
				ShapesValues.Add(gameObject4.name, shapeValues);
				array[i] = gameObject4;
				num4++;
			}
			else if (value >= num && value < num2)
			{
				GameObject gameObject5 = Object.Instantiate(Pyramid, new Vector3(0f, 100f, 0f), Quaternion.identity);
				gameObject5.name = "Pyramid_" + num5;
				gameObject5.transform.SetParent(gameObject2.transform);
				gameObject5.SetActive(value: false);
				ShapeValues shapeValues2 = new ShapeValues();
				shapeValues2.shapeLogic = gameObject5.GetComponent<ShapeLogic>();
				shapeValues2.shapeTakeDamage = gameObject5.GetComponent<ShapeTakeDamage>();
				ShapesValues.Add(gameObject5.name, shapeValues2);
				array[i] = gameObject5;
				num5++;
			}
			else if (value >= num2 && value < num3)
			{
				GameObject gameObject6 = Object.Instantiate(IcoSphere, new Vector3(0f, 100f, 0f), Quaternion.identity);
				gameObject6.name = "IcoSphere_" + num6;
				gameObject6.transform.SetParent(gameObject3.transform);
				gameObject6.SetActive(value: false);
				ShapeValues shapeValues3 = new ShapeValues();
				shapeValues3.shapeLogic = gameObject6.GetComponent<ShapeLogic>();
				shapeValues3.shapeTakeDamage = gameObject6.GetComponent<ShapeTakeDamage>();
				ShapesValues.Add(gameObject6.name, shapeValues3);
				array[i] = gameObject6;
				num6++;
			}
		}
		for (int j = 0; j < startShapes; j++)
		{
			SetShape(array[j]);
		}
	}

	public void SetShape(GameObject shape)
	{
		float x = Random.Range(0f - gameValues_Manager.ReturnLevelBounds().x, gameValues_Manager.ReturnLevelBounds().x);
		float z = Random.Range(0f - gameValues_Manager.ReturnLevelBounds().z, gameValues_Manager.ReturnLevelBounds().z);
		shape.transform.position = new Vector3(x, gameValues_Manager.heightSpawn, z);
		if (Physics.CheckBox(shape.transform.position, Vector3.one * 3f, Quaternion.identity, gameValues_Manager.spawnMask, QueryTriggerInteraction.Collide))
		{
			SetShape(shape);
		}
		else
		{
			shape.SetActive(value: true);
		}
	}

	public void MPInitSpawnShapes(ServerShape ServerShapes)
	{
		switch (ServerShapes.shapeType)
		{
		case Shapes.Cube:
		{
			GameObject gameObject3 = Object.Instantiate(MPCube);
			gameObject3.name = ServerShapes.ID + string.Empty;
			gameObject3.transform.SetParent(CubesParent.transform);
			MPShapesTakeDamage.Add(gameObject3.name, gameObject3.GetComponent<MPShapeTakeDamage>());
			MPShapesTakeDamage[gameObject3.name].serverShape = ServerShapes;
			MPShapesTakeDamage[gameObject3.name].InitSetPosition();
			break;
		}
		case Shapes.Pyramid:
		{
			GameObject gameObject2 = Object.Instantiate(MPPyramid);
			gameObject2.name = ServerShapes.ID + string.Empty;
			gameObject2.transform.SetParent(PyramidsParent.transform);
			MPShapesTakeDamage.Add(gameObject2.name, gameObject2.GetComponent<MPShapeTakeDamage>());
			MPShapesTakeDamage[gameObject2.name].serverShape = ServerShapes;
			MPShapesTakeDamage[gameObject2.name].InitSetPosition();
			break;
		}
		case Shapes.IcoSphere:
		{
			GameObject gameObject = Object.Instantiate(MPIcoSphere);
			gameObject.name = ServerShapes.ID + string.Empty;
			gameObject.transform.SetParent(IcoSpheresParent.transform);
			MPShapesTakeDamage.Add(gameObject.name, gameObject.GetComponent<MPShapeTakeDamage>());
			MPShapesTakeDamage[gameObject.name].serverShape = ServerShapes;
			MPShapesTakeDamage[gameObject.name].InitSetPosition();
			break;
		}
		}
	}
}
