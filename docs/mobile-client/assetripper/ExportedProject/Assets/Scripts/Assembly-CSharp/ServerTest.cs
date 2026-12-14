using System.Collections.Generic;
using UnityEngine;

public class ServerTest : MonoBehaviour
{
	public bool TestMode;

	private float distance = 3f;

	private float floorBoundary = 19f;

	private int positionsNumber = 20;

	private int diamondsNumber = 3;

	private int shapesNumber = 10;

	private List<Positions> AvailablePositions = new List<Positions>();

	private List<Positions> NotAvailablePositions = new List<Positions>();

	private ServerDiamond[] ServerDiamonds;

	private float possibilityCube = 0.6f;

	private float possibilityPyramid = 0.25f;

	private float possibilityIcoSphere = 0.15f;

	private ServerShape[] ServerShapes;

	private void Awake()
	{
		if (TestMode)
		{
			Object.DontDestroyOnLoad(base.gameObject);
			InitPositions();
			InitDiamondsValues();
			InitShapesValues();
		}
	}

	private void InitPositions()
	{
		for (int i = 0; i < positionsNumber; i++)
		{
			SetPositionValues(i);
		}
	}

	private void SetPositionValues(int ID)
	{
		float num = Random.Range(0f - floorBoundary, floorBoundary);
		float num2 = Random.Range(0f - floorBoundary, floorBoundary);
		bool flag = true;
		if (CheckEnterPosition(num, num2))
		{
			Positions positions = new Positions();
			positions.ID = ID;
			positions.xPos = num;
			positions.zPos = num2;
			AvailablePositions.Add(positions);
		}
		else
		{
			SetPositionValues(ID);
		}
	}

	private bool CheckEnterPosition(float posX, float posZ)
	{
		bool result = true;
		int count = AvailablePositions.Count;
		for (int i = 0; i < count; i++)
		{
			float num = posX - AvailablePositions[i].xPos;
			float num2 = posZ - AvailablePositions[i].zPos;
			if (num * num + num2 * num2 < distance * distance)
			{
				result = false;
				break;
			}
		}
		return result;
	}

	private Positions RandomPosition()
	{
		int index = Random.Range(0, AvailablePositions.Count);
		Positions positions = AvailablePositions[index];
		AvailablePositions.RemoveAt(index);
		NotAvailablePositions.Add(positions);
		return positions;
	}

	private Positions ExchangePosition(int ID)
	{
		Positions positions = null;
		Positions positions2 = null;
		int index = Random.Range(0, AvailablePositions.Count);
		positions = AvailablePositions[index];
		AvailablePositions.RemoveAt(index);
		int count = NotAvailablePositions.Count;
		for (int i = 0; i < count; i++)
		{
			if (NotAvailablePositions[i].ID == ID)
			{
				positions2 = NotAvailablePositions[i];
				NotAvailablePositions.RemoveAt(i);
				AvailablePositions.Add(positions2);
				break;
			}
		}
		NotAvailablePositions.Add(positions);
		MonoBehaviour.print("A " + AvailablePositions.Count);
		MonoBehaviour.print("NA " + NotAvailablePositions.Count);
		return positions;
	}

	private void InitDiamondsValues()
	{
		ServerDiamonds = new ServerDiamond[diamondsNumber];
		int num = ServerDiamonds.Length;
		for (int i = 0; i < num; i++)
		{
			ServerDiamond serverDiamond = new ServerDiamond();
			serverDiamond.ID = i;
			serverDiamond.positionValues = RandomPosition();
			ServerDiamonds[i] = serverDiamond;
		}
	}

	public void ExchangeDiamondPosition(int ID)
	{
		int num = ServerDiamonds.Length;
		for (int i = 0; i < num; i++)
		{
			if (ServerDiamonds[i].ID == ID)
			{
				ServerDiamonds[i].positionValues = ExchangePosition(ServerDiamonds[i].positionValues.ID);
				break;
			}
		}
	}

	public ServerDiamond ReturnDiamondPosition(int ID)
	{
		return ServerDiamonds[ID];
	}

	public ServerDiamond[] ReturnDiamonds()
	{
		return ServerDiamonds;
	}

	private void InitShapesValues()
	{
		ServerShapes = new ServerShape[shapesNumber];
		float num = possibilityCube;
		float num2 = possibilityCube + possibilityPyramid;
		float num3 = possibilityCube + possibilityPyramid + possibilityIcoSphere;
		int num4 = ServerShapes.Length;
		for (int i = 0; i < num4; i++)
		{
			float value = Random.value;
			ServerShape serverShape = new ServerShape();
			serverShape.ID = i;
			serverShape.positionValues = RandomPosition();
			if (value < num)
			{
				serverShape.shapeType = Shapes.Cube;
				serverShape.maxHealth = 10f;
				serverShape.currentHealth = 10f;
			}
			else if (value >= num && value < num2)
			{
				serverShape.shapeType = Shapes.Pyramid;
				serverShape.maxHealth = 20f;
				serverShape.currentHealth = 20f;
			}
			else if (value >= num2 && value < num3)
			{
				serverShape.shapeType = Shapes.IcoSphere;
				serverShape.maxHealth = 100f;
				serverShape.currentHealth = 100f;
			}
			ServerShapes[i] = serverShape;
		}
	}

	public void TakeDamageShape(int ID, float damage)
	{
		int num = ServerShapes.Length;
		for (int i = 0; i < num; i++)
		{
			if (ServerShapes[i].ID == ID)
			{
				ServerShapes[i].currentHealth -= damage;
				if (ServerShapes[i].currentHealth <= 0f)
				{
					ServerShapes[i].currentHealth = ServerShapes[i].maxHealth;
					ServerShapes[i].positionValues = ExchangePosition(ServerShapes[i].positionValues.ID);
				}
				break;
			}
		}
	}

	private void ExchangeShapePosition(int ID)
	{
		int num = ServerShapes.Length;
		for (int i = 0; i < num; i++)
		{
			if (ServerShapes[i].ID == ID)
			{
				ServerShapes[i].positionValues = ExchangePosition(ServerShapes[i].positionValues.ID);
				break;
			}
		}
	}

	public ServerShape ReturnShapePosition(int ID)
	{
		return ServerShapes[ID];
	}

	public float ReturnPercent(int ID)
	{
		return ServerShapes[ID].currentHealth / ServerShapes[ID].maxHealth;
	}

	public ServerShape[] ReturnShapes()
	{
		return ServerShapes;
	}
}
