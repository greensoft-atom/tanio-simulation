using UnityEngine;

public class MobInfo
{
	public int ID = -1;

	public bool isGenerating = true;

	public GameObject gameObject;

	public Transform transform;

	public Vector3 startPosRange;

	public BulletLogic bulletLogic;

	public MobMovement mobMovement;

	public MobInfo(GameObject go, Vector3 startPos, AllReferencesManager localReferencesManager, int ID)
	{
		this.ID = ID;
		gameObject = go;
		startPosRange = startPos;
		transform = gameObject.GetComponent<Transform>();
		bulletLogic = gameObject.GetComponent<BulletLogic>();
		mobMovement = gameObject.GetComponent<MobMovement>();
		mobMovement.mob = this;
		if (bulletLogic != null)
		{
			bulletLogic.ID = ID;
		}
	}
}
