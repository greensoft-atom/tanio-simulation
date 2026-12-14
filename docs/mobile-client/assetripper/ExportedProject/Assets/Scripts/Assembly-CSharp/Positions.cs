using UnityEngine;

public class Positions
{
	public int ID;

	public float xPos;

	public float zPos;

	public Vector3 GetPosition()
	{
		return new Vector3(xPos, 0f, zPos);
	}
}
